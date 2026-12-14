package com.college.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MonthlyStockSummary {
    private Long itemId;
    private String itemCode;
    private String itemName;
    private Integer totalInward;
    private Integer totalOutward;
    private Integer closingBalance;
}
