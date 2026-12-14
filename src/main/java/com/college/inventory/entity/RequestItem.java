package com.college.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(
    name = "request_items",
    uniqueConstraints = @UniqueConstraint(name = "uk_req_items_request_item", columnNames = {"request_id", "item_id"})
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RequestItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false)
    private Request request;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id", nullable = false)
    private Item item;

    @Column(name = "requested_qty", nullable = false)
    private Integer requestedQty;

    @Column(name = "ietw_recommended_qty")
    private Integer ietwRecommendedQty;

    @Column(name = "gsssr_approved_qty")
    private Integer gsssrApprovedQty;

    @Column(name = "issued_qty", nullable = false)
    @Builder.Default
    private Integer issuedQty = 0;
}
