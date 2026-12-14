package com.college.inventory.integration;

import com.college.inventory.entity.*;
import com.college.inventory.entity.enums.RequestStatus;
import com.college.inventory.entity.enums.TransactionType;
import com.college.inventory.repository.*;
import com.college.inventory.security.CustomUserDetailsService;
import com.college.inventory.service.StockService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.file.Path;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EndToEndWorkflowIntegrationTest {

    @TempDir
    static Path tempDir;

    @DynamicPropertySource
    static void registerTempDirs(DynamicPropertyRegistry registry) {
        registry.add("inventory.backup.dir", () -> tempDir.resolve("backups").toString());
        registry.add("inventory.backup.uploads-dir", () -> tempDir.resolve("uploads").toString());
        registry.add("inventory.backup.mysqldump-path", () -> "nonexistent_mysqldump");
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private CustomUserDetailsService userDetailsService;
    @Autowired private ItemRepository itemRepository;
    @Autowired private RequestRepository requestRepository;
    @Autowired private DepartmentInventoryRepository departmentInventoryRepository;
    @Autowired private StockBookRepository stockBookRepository;
    @Autowired private PdfExportLogRepository pdfExportLogRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private StockService stockService;

    @Test
    void fullWorkflowAndStockRulesAndBackupChecklist() throws Exception {
        UserDetails deptUser = userDetailsService.loadUserByUsername("dept_cse");
        UserDetails ietwUser = userDetailsService.loadUserByUsername("ietw_admin");
        UserDetails gsssrUser = userDetailsService.loadUserByUsername("gsssr_admin");

        Item paper = itemRepository.findByCode("STAT-001").orElseThrow();
        int initialQty = paper.getQuantity();

        // Stock rule checks: INWARD 10 then ADJUSTMENT -3 -> net +7, StockBook outward 3
        mockMvc.perform(post("/inventory/transactions")
                .with(user(ietwUser)).with(csrf())
                .param("itemId", String.valueOf(paper.getId()))
                .param("type", "INWARD")
                .param("quantity", "10")
                .param("remarks", "E2E inward"))
            .andExpect(status().is3xxRedirection());

        mockMvc.perform(post("/inventory/transactions")
                .with(user(ietwUser)).with(csrf())
                .param("itemId", String.valueOf(paper.getId()))
                .param("type", "ADJUSTMENT")
                .param("quantity", "-3")
                .param("remarks", "E2E adj"))
            .andExpect(status().is3xxRedirection());

        Item updatedPaper = itemRepository.findByCode("STAT-001").orElseThrow();
        assertEquals(initialQty + 7, updatedPaper.getQuantity());
        List<StockBook> bookEntries = stockBookRepository.findByItemIdOrderByEntryDateDesc(paper.getId());
        assertEquals(3, bookEntries.get(0).getOutwardQty());

        // IETW direct OUTWARD rejected via HTTP controller
        mockMvc.perform(post("/inventory/transactions")
                .with(user(ietwUser)).with(csrf())
                .param("itemId", String.valueOf(paper.getId()))
                .param("type", "OUTWARD")
                .param("quantity", "1"))
            .andExpect(status().isForbidden());

        // 1. Department creates request -> PENDING_IETW
        mockMvc.perform(post("/requests")
                .with(user(deptUser)).with(csrf())
                .param("itemIds", String.valueOf(paper.getId()))
                .param("quantities", "5")
                .param("remarks", "Lab printing"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/requests"));

        // 2. IETW consolidates -> CONSOLIDATED_BY_IETW
        mockMvc.perform(post("/requests/consolidate").with(user(ietwUser)).with(csrf()))
            .andExpect(status().is3xxRedirection());

        Request merged1 = requestRepository.findMergedRequestsAwaitingGsssrApproval().get(0);
        assertEquals(RequestStatus.CONSOLIDATED_BY_IETW, merged1.getStatus());

        // 3. GSSSR rejects -> originals back to PENDING_IETW, department still sees "Pending"
        mockMvc.perform(post("/requests/approval/" + merged1.getId() + "/decide")
                .with(user(gsssrUser)).with(csrf())
                .param("decision", "REJECTED_BY_GSSSR")
                .param("remarks", "Re-verify"))
            .andExpect(status().is3xxRedirection());

        mockMvc.perform(get("/requests").with(user(deptUser)))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Pending")));

        assertFalse(requestRepository.findPendingRequestsForConsolidation().isEmpty());

        // 4. Consolidate again -> GSSSR approves -> IETW distributes & issues
        mockMvc.perform(post("/requests/consolidate").with(user(ietwUser)).with(csrf()))
            .andExpect(status().is3xxRedirection());

        Request merged2 = requestRepository.findMergedRequestsAwaitingGsssrApproval().get(0);
        mockMvc.perform(post("/requests/approval/" + merged2.getId() + "/decide")
                .with(user(gsssrUser)).with(csrf())
                .param("decision", "APPROVED_BY_GSSSR"))
            .andExpect(status().is3xxRedirection());

        Long cseDeptId = userRepository.findByUsername("dept_cse").orElseThrow().getDepartment().getId();
        mockMvc.perform(post("/distribution/" + merged2.getId() + "/issue")
                .with(user(ietwUser)).with(csrf())
                .param("alloc_" + paper.getId() + "_" + cseDeptId, "5"))
            .andExpect(status().is3xxRedirection());

        // 5. Department "My Stock" updated
        DepartmentInventory cseInv = departmentInventoryRepository.findByDepartmentIdAndItemId(cseDeptId, paper.getId()).orElseThrow();
        assertEquals(5, cseInv.getQuantity());
        assertEquals(initialQty + 2, itemRepository.findByCode("STAT-001").orElseThrow().getQuantity());

        // 6. GSSSR downloads Stock Book PDF + Excel export
        MvcResult pdfRes = mockMvc.perform(get("/reports/stock-book/pdf")
                .with(user(gsssrUser))
                .param("itemId", String.valueOf(paper.getId())))
            .andExpect(status().isOk())
            .andReturn();
        assertTrue(pdfRes.getResponse().getContentAsByteArray().length > 100);
        assertFalse(pdfExportLogRepository.findAll().isEmpty());

        MvcResult xlsxRes = mockMvc.perform(get("/reports/export/stock")
                .with(user(gsssrUser))
                .param("format", "xlsx"))
            .andExpect(status().isOk())
            .andReturn();
        assertTrue(xlsxRes.getResponse().getContentAsByteArray().length > 100);

        // 7. GSSSR creates manual backup and dashboard banner shows healthy (alert-success)
        mockMvc.perform(post("/admin/backups/create").with(user(gsssrUser)).with(csrf()))
            .andExpect(status().is3xxRedirection());

        mockMvc.perform(get("/dashboard").with(user(gsssrUser)))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("alert-success")));
    }
}
