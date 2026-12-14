package com.college.inventory.service;

import com.college.inventory.entity.*;
import com.college.inventory.entity.enums.Role;
import com.college.inventory.entity.enums.TransactionType;
import com.college.inventory.entity.enums.UserStatus;
import com.college.inventory.exception.InsufficientStockException;
import com.college.inventory.exception.UnauthorizedOperationException;
import com.college.inventory.repository.ItemRepository;
import com.college.inventory.repository.StockBookRepository;
import com.college.inventory.repository.StockTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StockServiceTest {

    @Mock
    private ItemRepository itemRepository;
    @Mock
    private StockTransactionRepository stockTransactionRepository;
    @Mock
    private StockBookRepository stockBookRepository;

    @InjectMocks
    private StockService stockService;

    private Item item;
    private User ietwUser;
    private User gsssrUser;

    @BeforeEach
    void setUp() {
        Department adminDept = Department.builder().id(1L).code("ADMIN").name("Admin").isAdminDepartment(true).build();
        Category cat = Category.builder().id(1L).code("STAT").name("Stationery").build();
        item = Item.builder()
            .id(10L)
            .code("STAT-001")
            .name("A4 Paper")
            .category(cat)
            .quantity(0)
            .unit("Ream")
            .price(new BigDecimal("280.00"))
            .active(true)
            .build();
        ietwUser = User.builder().id(2L).username("ietw").role(Role.IETW).status(UserStatus.ACTIVE).department(adminDept).build();
        gsssrUser = User.builder().id(3L).username("gsssr").role(Role.GSSSR).status(UserStatus.ACTIVE).department(adminDept).build();
    }

    @Test
    void inward10ThenAdjustmentMinus3YieldsBalance7AndOutward3InStockBook() {
        when(itemRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(item));
        when(itemRepository.save(any(Item.class))).thenAnswer(inv -> inv.getArgument(0));
        when(stockTransactionRepository.save(any(StockTransaction.class))).thenAnswer(inv -> {
            StockTransaction tx = inv.getArgument(0);
            tx.setCreatedAt(LocalDateTime.now());
            return tx;
        });
        when(stockBookRepository.save(any(StockBook.class))).thenAnswer(inv -> inv.getArgument(0));

        StockTransaction inward = stockService.recordTransaction(10L, TransactionType.INWARD, 10, "Initial receipt", ietwUser);
        assertEquals(0, inward.getQtyBefore());
        assertEquals(10, inward.getQtyAfter());
        assertEquals(10, item.getQuantity());

        StockTransaction adj = stockService.recordTransaction(10L, TransactionType.ADJUSTMENT, -3, "Damaged", ietwUser);
        assertEquals(10, adj.getQtyBefore());
        assertEquals(7, adj.getQtyAfter());
        assertEquals(7, item.getQuantity());

        ArgumentCaptor<StockBook> bookCaptor = ArgumentCaptor.forClass(StockBook.class);
        verify(stockBookRepository, times(2)).save(bookCaptor.capture());

        StockBook secondEntry = bookCaptor.getAllValues().get(1);
        assertEquals(0, secondEntry.getInwardQty());
        assertEquals(3, secondEntry.getOutwardQty());
        assertEquals(7, secondEntry.getBalance());
    }

    @Test
    void negativeResultingStockIsRejected() {
        item.setQuantity(2);
        when(itemRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(item));

        assertThrows(InsufficientStockException.class,
            () -> stockService.recordTransaction(10L, TransactionType.OUTWARD, 5, "Too much", gsssrUser));

        verify(stockTransactionRepository, never()).save(any());
        verify(stockBookRepository, never()).save(any());
        assertEquals(2, item.getQuantity());
    }

    @Test
    void ietwPostingOutwardDirectlyIsRejected() {
        assertThrows(UnauthorizedOperationException.class,
            () -> stockService.recordTransaction(10L, TransactionType.OUTWARD, 2, "Direct outward", ietwUser));

        verify(itemRepository, never()).findByIdForUpdate(any());
    }
}
