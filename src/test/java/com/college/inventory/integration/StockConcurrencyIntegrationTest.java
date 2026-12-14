package com.college.inventory.integration;

import com.college.inventory.entity.Item;
import com.college.inventory.entity.User;
import com.college.inventory.entity.enums.TransactionType;
import com.college.inventory.exception.InsufficientStockException;
import com.college.inventory.repository.ItemRepository;
import com.college.inventory.repository.UserRepository;
import com.college.inventory.security.CustomUserDetailsService;
import com.college.inventory.service.StockService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
class StockConcurrencyIntegrationTest {

    @Autowired private StockService stockService;
    @Autowired private ItemRepository itemRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private CustomUserDetailsService userDetailsService;

    @Test
    void concurrentOutwardRequestsNeverProduceNegativeStock() throws Exception {
        Item item = itemRepository.findByCode("ELEC-001").orElseThrow();
        User gsssr = userRepository.findByUsername("gsssr_admin").orElseThrow();
        UserDetails gsssrPrincipal = userDetailsService.loadUserByUsername("gsssr_admin");

        // Reset item quantity to exactly 10 via StockService
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(gsssrPrincipal, null, gsssrPrincipal.getAuthorities())
        );
        try {
            int current = item.getQuantity();
            if (current != 10) {
                stockService.recordTransaction(item.getId(), TransactionType.ADJUSTMENT, 10 - current, "Reset to 10", gsssr);
            }
        } finally {
            SecurityContextHolder.clearContext();
        }

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger(0);
        AtomicInteger insufficientFailures = new AtomicInteger(0);

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(gsssrPrincipal, null, gsssrPrincipal.getAuthorities())
                );
                ready.countDown();
                start.await();
                try {
                    stockService.recordTransaction(item.getId(), TransactionType.OUTWARD, 7, "Concurrent-" + idx, gsssr);
                    successes.incrementAndGet();
                } catch (InsufficientStockException e) {
                    insufficientFailures.incrementAndGet();
                } finally {
                    SecurityContextHolder.clearContext();
                }
                return null;
            }));
        }

        ready.await(5, TimeUnit.SECONDS);
        start.countDown();
        for (Future<?> f : futures) {
            f.get(10, TimeUnit.SECONDS);
        }
        pool.shutdown();

        Item finalItem = itemRepository.findById(item.getId()).orElseThrow();
        assertEquals(1, successes.get(), "Exactly one OUTWARD 7 should succeed out of stock 10");
        assertEquals(1, insufficientFailures.get(), "Second concurrent OUTWARD 7 must be rejected");
        assertEquals(3, finalItem.getQuantity());
        assertTrue(finalItem.getQuantity() >= 0);
    }
}
