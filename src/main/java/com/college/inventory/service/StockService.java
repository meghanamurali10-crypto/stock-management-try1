package com.college.inventory.service;

import com.college.inventory.dto.MonthlyStockSummary;
import com.college.inventory.entity.Item;
import com.college.inventory.entity.StockBook;
import com.college.inventory.entity.StockTransaction;
import com.college.inventory.entity.User;
import com.college.inventory.entity.enums.Role;
import com.college.inventory.entity.enums.TransactionType;
import com.college.inventory.exception.BusinessException;
import com.college.inventory.exception.InsufficientStockException;
import com.college.inventory.exception.ResourceNotFoundException;
import com.college.inventory.exception.UnauthorizedOperationException;
import com.college.inventory.repository.ItemRepository;
import com.college.inventory.repository.StockBookRepository;
import com.college.inventory.repository.StockTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class StockService {

    private final ItemRepository itemRepository;
    private final StockTransactionRepository stockTransactionRepository;
    private final StockBookRepository stockBookRepository;

    @Transactional
    @PreAuthorize("hasAnyRole('IETW', 'GSSSR')")
    public StockTransaction recordTransaction(
        Long itemId,
        TransactionType type,
        Integer quantity,
        String remarks,
        User currentUser
    ) {
        if (currentUser == null || currentUser.getRole() == Role.DEPARTMENT) {
            throw new UnauthorizedOperationException("Department users cannot post central stock transactions");
        }
        if (currentUser.getRole() == Role.IETW && type == TransactionType.OUTWARD) {
            throw new UnauthorizedOperationException("IETW is not allowed to post OUTWARD transactions directly");
        }
        return applyStockMutation(itemId, type, quantity, remarks, currentUser);
    }

    /**
     * System-initiated OUTWARD deduction when IETW/GSSSR issues approved indent stock.
     * Uses the same locked, transactional mutation path as manual transactions.
     */
    @Transactional
    public StockTransaction recordSystemOutwardForIssue(
        Long itemId,
        Integer quantity,
        String remarks,
        User currentUser
    ) {
        if (currentUser == null || (currentUser.getRole() != Role.IETW && currentUser.getRole() != Role.GSSSR)) {
            throw new UnauthorizedOperationException("Only IETW or GSSSR can issue approved central stock");
        }
        return applyStockMutation(itemId, TransactionType.OUTWARD, quantity, remarks, currentUser);
    }

    private StockTransaction applyStockMutation(
        Long itemId,
        TransactionType type,
        Integer quantity,
        String remarks,
        User currentUser
    ) {
        if (type == null) {
            throw new BusinessException("Transaction type is required");
        }
        if (quantity == null) {
            throw new BusinessException("Quantity is required");
        }
        if (type == TransactionType.ADJUSTMENT) {
            if (quantity == 0) {
                throw new BusinessException("Adjustment quantity cannot be zero");
            }
        } else if (quantity <= 0) {
            throw new BusinessException("Quantity must be greater than zero for " + type);
        }

        Item item = itemRepository.findByIdForUpdate(itemId)
            .orElseThrow(() -> new ResourceNotFoundException("Item not found: " + itemId));

        int qtyBefore = item.getQuantity();
        int delta;
        int inwardQty = 0;
        int outwardQty = 0;

        switch (type) {
            case INWARD, RETURN -> {
                delta = quantity;
                inwardQty = quantity;
            }
            case OUTWARD -> {
                delta = -quantity;
                outwardQty = quantity;
            }
            case ADJUSTMENT -> {
                delta = quantity;
                if (quantity > 0) {
                    inwardQty = quantity;
                } else {
                    outwardQty = Math.abs(quantity);
                }
            }
            default -> throw new BusinessException("Unsupported transaction type: " + type);
        }

        int qtyAfter = qtyBefore + delta;
        if (qtyAfter < 0) {
            throw new InsufficientStockException(
                "Insufficient stock for item " + item.getCode() + ": available=" + qtyBefore + ", requested change=" + delta
            );
        }

        item.setQuantity(qtyAfter);
        itemRepository.save(item);

        StockTransaction transaction = StockTransaction.builder()
            .item(item)
            .type(type)
            .quantity(quantity)
            .qtyBefore(qtyBefore)
            .qtyAfter(qtyAfter)
            .remarks(remarks)
            .createdBy(currentUser)
            .build();
        StockTransaction savedTx = stockTransactionRepository.save(transaction);

        StockBook stockBook = StockBook.builder()
            .item(item)
            .transaction(savedTx)
            .inwardQty(inwardQty)
            .outwardQty(outwardQty)
            .balance(qtyAfter)
            .entryDate(savedTx.getCreatedAt())
            .build();
        stockBookRepository.save(stockBook);

        return savedTx;
    }

    @Transactional(readOnly = true)
    public List<StockBook> getStockBook(Long itemId, LocalDateTime from, LocalDateTime to) {
        if (from != null && to != null) {
            return stockBookRepository.findByItemIdAndEntryDateBetweenOrderByEntryDateAsc(itemId, from, to);
        }
        return stockBookRepository.findByItemIdOrderByEntryDateDesc(itemId);
    }

    @Transactional(readOnly = true)
    public List<MonthlyStockSummary> getMonthlyReport(int year, int month) {
        YearMonth ym = YearMonth.of(year, month);
        LocalDateTime start = ym.atDay(1).atStartOfDay();
        LocalDateTime end = ym.atEndOfMonth().atTime(23, 59, 59, 999_999_999);
        return getRangeReport(start, end);
    }

    @Transactional(readOnly = true)
    public List<MonthlyStockSummary> getRangeReport(LocalDateTime start, LocalDateTime end) {
        List<StockBook> entries = stockBookRepository.findByEntryDateBetweenOrderByEntryDateAsc(start, end);
        Map<Long, MonthlyStockSummary> summaryMap = new LinkedHashMap<>();

        for (StockBook entry : entries) {
            Item item = entry.getItem();
            MonthlyStockSummary summary = summaryMap.computeIfAbsent(
                item.getId(),
                id -> MonthlyStockSummary.builder()
                    .itemId(id)
                    .itemCode(item.getCode())
                    .itemName(item.getName())
                    .totalInward(0)
                    .totalOutward(0)
                    .closingBalance(entry.getBalance())
                    .build()
            );
            summary.setTotalInward(summary.getTotalInward() + entry.getInwardQty());
            summary.setTotalOutward(summary.getTotalOutward() + entry.getOutwardQty());
            summary.setClosingBalance(entry.getBalance());
        }

        return new ArrayList<>(summaryMap.values());
    }
}
