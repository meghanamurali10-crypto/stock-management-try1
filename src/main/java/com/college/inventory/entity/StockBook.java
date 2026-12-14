package com.college.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "stock_book")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StockBook {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id", nullable = false)
    private Item item;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "transaction_id", nullable = false, unique = true)
    private StockTransaction transaction;

    @Column(name = "inward_qty", nullable = false)
    @Builder.Default
    private Integer inwardQty = 0;

    @Column(name = "outward_qty", nullable = false)
    @Builder.Default
    private Integer outwardQty = 0;

    @Column(nullable = false)
    private Integer balance;

    @Column(name = "entry_date", nullable = false)
    private LocalDateTime entryDate;

    @PrePersist
    protected void onCreate() {
        if (this.entryDate == null) {
            this.entryDate = LocalDateTime.now();
        }
    }
}
