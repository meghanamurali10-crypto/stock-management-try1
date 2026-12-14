package com.college.inventory.service;

import com.college.inventory.entity.*;
import com.college.inventory.entity.enums.RequestStatus;
import com.college.inventory.entity.enums.Role;
import com.college.inventory.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    @Mock
    private RequestRepository requestRepository;
    @Spy
    private RequestService requestService = new RequestService(null, null, null, null);
    @Mock
    private ItemRepository itemRepository;
    @Mock
    private StockService stockService;
    @Mock
    private ExcelImportLogRepository excelImportLogRepository;
    @Mock
    private PdfExportLogRepository pdfExportLogRepository;
    @Mock
    private AuditService auditService;

    @InjectMocks
    private ReportService reportService;

    @Test
    void generateRequestIndentPdfProducesPdfAndLogsExport() {
        Department cse = Department.builder().id(2L).code("CSE").name("CSE").build();
        User user = User.builder().id(10L).username("dept_cse").role(Role.DEPARTMENT).department(cse).build();
        Item item = Item.builder().id(1L).code("STAT-001").name("A4 Paper").build();
        Request req = Request.builder()
            .id(5L)
            .requestNo("REQ-20261214-ABC123")
            .department(cse)
            .status(RequestStatus.PENDING_IETW)
            .createdAt(LocalDateTime.now())
            .build();
        req.getItems().add(RequestItem.builder().request(req).item(item).requestedQty(10).issuedQty(0).build());

        when(requestRepository.findById(5L)).thenReturn(Optional.of(req));

        byte[] pdf = reportService.generateRequestIndentPdf(5L, user, "127.0.0.1");
        assertTrue(pdf.length > 100);
        assertTrue(new String(pdf, 0, 4).equals("%PDF"));
        verify(pdfExportLogRepository).save(any(PdfExportLog.class));
        verify(auditService).logActivity(eq(user), eq("PDF_EXPORT"), anyString(), eq("127.0.0.1"));
    }
}
