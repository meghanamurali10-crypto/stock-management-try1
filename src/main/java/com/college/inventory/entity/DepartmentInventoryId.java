package com.college.inventory.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.*;

import java.io.Serializable;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class DepartmentInventoryId implements Serializable {

    @Column(name = "department_id", nullable = false)
    private Long departmentId;

    @Column(name = "item_id", nullable = false)
    private Long itemId;
}
