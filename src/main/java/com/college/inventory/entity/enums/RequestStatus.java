package com.college.inventory.entity.enums;

public enum RequestStatus {
    PENDING_IETW,
    CONSOLIDATED_BY_IETW,
    CONSOLIDATED,
    APPROVED_BY_GSSSR,
    PARTIALLY_APPROVED_BY_GSSSR,
    REJECTED_BY_GSSSR,
    PARTIALLY_ISSUED,
    ISSUED;

    /**
     * Maps internal workflow status to the simplified status visible to departments.
     * Rejection by GSSSR is intentionally hidden from departments and shown as "Pending".
     */
    public String toDepartmentVisibleStatus() {
        return switch (this) {
            case PENDING_IETW, CONSOLIDATED_BY_IETW, CONSOLIDATED, REJECTED_BY_GSSSR -> "Pending";
            case APPROVED_BY_GSSSR, PARTIALLY_APPROVED_BY_GSSSR -> "Approved";
            case PARTIALLY_ISSUED -> "Partially Issued";
            case ISSUED -> "Issued";
        };
    }
}
