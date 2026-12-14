package com.college.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ItemDistributionPlan {
    private Long itemId;
    private String itemCode;
    private String itemName;
    private Integer centralStock;
    private Integer approvedQty;
    @Builder.Default
    private List<DepartmentAllocation> allocations = new ArrayList<>();
}
