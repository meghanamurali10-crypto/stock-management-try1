package com.college.inventory.service;

import com.college.inventory.entity.*;
import com.college.inventory.entity.enums.Role;
import com.college.inventory.entity.enums.TransactionType;
import com.college.inventory.repository.CategoryRepository;
import com.college.inventory.repository.ExcelImportLogRepository;
import com.college.inventory.repository.ItemRepository;
import com.college.inventory.repository.RequestRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExcelCsvServiceTest {

    @Mock
    private ItemRepository itemRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private RequestRepository requestRepository;
    @Mock
    private ExcelImportLogRepository excelImportLogRepository;
    @Mock
    private StockService stockService;
    @Mock
    private AuditService auditService;

    @InjectMocks
    private ExcelCsvService excelCsvService;

    @Test
    void importCsvCreatesMissingCategoryNewItemAndInwardTransactionOnlyForNewItems() {
        String csv = """
            code,name,category,quantity,unit,price,min,location,description
            NEW-001,HDMI Cable,Cables,15,Piece,250.00,5,Rack D1,2m HDMI
            OLD-001,A4 Paper,Stationery,99,Ream,280.00,10,Rack A1,Updated desc
            """;
        MockMultipartFile file = new MockMultipartFile(
            "file", "items.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)
        );
        User admin = User.builder().id(1L).username("gsssr").role(Role.GSSSR).build();

        Category stat = Category.builder().id(1L).code("STAT").name("Stationery").build();
        Category cables = Category.builder().id(2L).code("CABLES").name("Cables").build();
        Item existing = Item.builder().id(50L).code("OLD-001").name("A4 Paper").category(stat).quantity(20).build();

        when(categoryRepository.findByNameIgnoreCase("Cables")).thenReturn(Optional.empty());
        when(categoryRepository.findByCode("CABLES")).thenReturn(Optional.empty());
        when(categoryRepository.save(any(Category.class))).thenReturn(cables);
        when(categoryRepository.findByNameIgnoreCase("Stationery")).thenReturn(Optional.of(stat));

        when(itemRepository.findByCode("NEW-001")).thenReturn(Optional.empty());
        when(itemRepository.save(argThat(i -> i != null && "NEW-001".equals(i.getCode()))))
            .thenAnswer(inv -> {
                Item item = inv.getArgument(0);
                item.setId(99L);
                return item;
            });
        when(itemRepository.findByCode("OLD-001")).thenReturn(Optional.of(existing));
        when(itemRepository.save(argThat(i -> i != null && "OLD-001".equals(i.getCode())))).thenReturn(existing);

        int count = excelCsvService.importItems(file, admin, "127.0.0.1");

        assertEquals(2, count);
        verify(stockService, times(1)).recordTransaction(eq(99L), eq(TransactionType.INWARD), eq(15), anyString(), eq(admin));
        verify(stockService, never()).recordTransaction(eq(50L), any(), anyInt(), anyString(), any());
        verify(excelImportLogRepository).save(any(ExcelImportLog.class));
    }
}
