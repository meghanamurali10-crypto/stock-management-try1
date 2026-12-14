package com.college.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DepartmentAllocation {
    private Long sourceRequestId;
    private Long departmentId;
    private String departmentCode;
    private String departmentName;
    private Integer requestedQty;
    private Integer allocatedQty;
}
