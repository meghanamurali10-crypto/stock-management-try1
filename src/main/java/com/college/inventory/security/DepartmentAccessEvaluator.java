package com.college.inventory.security;

import com.college.inventory.entity.enums.Role;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component("deptAccess")
public class DepartmentAccessEvaluator {

    public boolean canAccessDepartment(Authentication authentication, Long departmentId) {
        if (authentication == null || !(authentication.getPrincipal() instanceof CustomUserDetails details)) {
            return false;
        }
        if (details.getRole() == Role.GSSSR || details.getRole() == Role.IETW) {
            return true;
        }
        return details.getRole() == Role.DEPARTMENT
            && details.getDepartmentId() != null
            && details.getDepartmentId().equals(departmentId);
    }
}
