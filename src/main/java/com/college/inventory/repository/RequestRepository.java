package com.college.inventory.repository;

import com.college.inventory.entity.Request;
import com.college.inventory.entity.enums.RequestStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RequestRepository extends JpaRepository<Request, Long> {

    @Override
    @EntityGraph(attributePaths = {"department", "items", "items.item"})
    Optional<Request> findById(Long id);

    Optional<Request> findByRequestNo(String requestNo);

    @EntityGraph(attributePaths = {"department", "items", "items.item"})
    List<Request> findByDepartmentIdOrderByCreatedAtDesc(Long departmentId);

    @EntityGraph(attributePaths = {"department", "items", "items.item"})
    @Query("""
        SELECT r FROM Request r
        WHERE r.status = :status
          AND r.department.isAdminDepartment = false
        ORDER BY r.createdAt ASC
        """)
    List<Request> findPendingRequestsForConsolidation(@Param("status") RequestStatus status);

    default List<Request> findPendingRequestsForConsolidation() {
        return findPendingRequestsForConsolidation(RequestStatus.PENDING_IETW);
    }

    @Query("""
        SELECT r FROM Request r
        JOIN FETCH r.department d
        WHERE r.status = :status
          AND d.isAdminDepartment = true
        ORDER BY r.createdAt ASC
        """)
    List<Request> findMergedRequestsAwaitingGsssrApproval(@Param("status") RequestStatus status);

    default List<Request> findMergedRequestsAwaitingGsssrApproval() {
        return findMergedRequestsAwaitingGsssrApproval(RequestStatus.CONSOLIDATED_BY_IETW);
    }

    @Query("""
        SELECT r FROM Request r
        JOIN FETCH r.department d
        WHERE r.status IN :statuses
          AND d.isAdminDepartment = true
        ORDER BY r.updatedAt DESC
        """)
    List<Request> findApprovedRequestsAwaitingDistribution(@Param("statuses") Collection<RequestStatus> statuses);

    default List<Request> findApprovedRequestsAwaitingDistribution() {
        return findApprovedRequestsAwaitingDistribution(List.of(
            RequestStatus.APPROVED_BY_GSSSR,
            RequestStatus.PARTIALLY_APPROVED_BY_GSSSR,
            RequestStatus.PARTIALLY_ISSUED
        ));
    }
}
