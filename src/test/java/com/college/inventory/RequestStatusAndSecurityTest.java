package com.college.inventory;

import com.college.inventory.entity.enums.RequestStatus;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequestStatusAndSecurityTest {

    @Test
    void departmentVisibleStatusHidesInternalAndRejectedStates() {
        assertEquals("Pending", RequestStatus.PENDING_IETW.toDepartmentVisibleStatus());
        assertEquals("Pending", RequestStatus.CONSOLIDATED_BY_IETW.toDepartmentVisibleStatus());
        assertEquals("Pending", RequestStatus.CONSOLIDATED.toDepartmentVisibleStatus());
        assertEquals("Pending", RequestStatus.REJECTED_BY_GSSSR.toDepartmentVisibleStatus());

        assertEquals("Approved", RequestStatus.APPROVED_BY_GSSSR.toDepartmentVisibleStatus());
        assertEquals("Approved", RequestStatus.PARTIALLY_APPROVED_BY_GSSSR.toDepartmentVisibleStatus());

        assertEquals("Partially Issued", RequestStatus.PARTIALLY_ISSUED.toDepartmentVisibleStatus());
        assertEquals("Issued", RequestStatus.ISSUED.toDepartmentVisibleStatus());
    }

    @Test
    void seedPasswordHashMatchesDefaultPassword() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        String seedHash = "$2a$10$zWQsm70gF0mxfczf04w/W.qhv4do27Qit26JaDksurOhldBBAMVJ.";
        assertTrue(encoder.matches("Password@123", seedHash));
    }
}
