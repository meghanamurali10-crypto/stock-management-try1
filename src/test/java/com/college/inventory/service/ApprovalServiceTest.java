package com.college.inventory.service;

import com.college.inventory.entity.*;
import com.college.inventory.entity.enums.RequestStatus;
import com.college.inventory.entity.enums.Role;
import com.college.inventory.entity.enums.UserStatus;
import com.college.inventory.repository.RequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ApprovalServiceTest {

    @Mock
    private RequestRepository requestRepository;
    @Spy
    private RequestService requestService = new RequestService(null, null, null, null);
    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private ApprovalService approvalService;

    private User gsssrUser;
    private Request mergedRequest;
    private Request source1;
    private Request source2;
    private Item item;

    @BeforeEach
    void setUp() {
        Department adminDept = Department.builder().id(1L).code("ADMIN").isAdminDepartment(true).build();
        Department cseDept = Department.builder().id(2L).code("CSE").isAdminDepartment(false).build();
        Department eceDept = Department.builder().id(3L).code("ECE").isAdminDepartment(false).build();
        gsssrUser = User.builder().id(99L).username("gsssr").role(Role.GSSSR).status(UserStatus.ACTIVE).department(adminDept).build();
        item = Item.builder().id(100L).code("STAT-001").name("A4 Paper").build();

        source1 = Request.builder().id(1L).requestNo("REQ-1").department(cseDept).status(RequestStatus.CONSOLIDATED).build();
        source2 = Request.builder().id(2L).requestNo("REQ-2").department(eceDept).status(RequestStatus.CONSOLIDATED).build();

        mergedRequest = Request.builder()
            .id(10L)
            .requestNo("CONS-1")
            .department(adminDept)
            .status(RequestStatus.CONSOLIDATED_BY_IETW)
            .sourceRequestIds("1,2")
            .build();
        mergedRequest.getItems().add(RequestItem.builder()
            .request(mergedRequest)
            .item(item)
            .requestedQty(10)
            .ietwRecommendedQty(10)
            .build());
    }

    @Test
    void approveAllSetsApprovedStatusAndNotifiesIetwAndDepartments() {
        when(requestRepository.findById(10L)).thenReturn(Optional.of(mergedRequest));
        when(requestRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(source1, source2));
        when(requestRepository.save(any(Request.class))).thenAnswer(inv -> inv.getArgument(0));

        Request result = approvalService.decide(10L, RequestStatus.APPROVED_BY_GSSSR, Map.of(), "Approved", gsssrUser);

        assertEquals(RequestStatus.APPROVED_BY_GSSSR, result.getStatus());
        assertEquals(10, result.getItems().get(0).getGsssrApprovedQty());
        assertEquals(RequestStatus.APPROVED_BY_GSSSR, source1.getStatus());
        assertEquals(RequestStatus.APPROVED_BY_GSSSR, source2.getStatus());
        verify(notificationService).notifyRole(eq(Role.IETW), anyString(), anyString());
        verify(notificationService, times(2)).notifyDepartment(anyLong(), anyString(), anyString());
    }

    @Test
    void partialApprovalStoresPerLineApprovedQty() {
        when(requestRepository.findById(10L)).thenReturn(Optional.of(mergedRequest));
        when(requestRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(source1, source2));
        when(requestRepository.save(any(Request.class))).thenAnswer(inv -> inv.getArgument(0));

        Request result = approvalService.decide(
            10L,
            RequestStatus.PARTIALLY_APPROVED_BY_GSSSR,
            Map.of(100L, 7),
            "Partial budget",
            gsssrUser
        );

        assertEquals(RequestStatus.PARTIALLY_APPROVED_BY_GSSSR, result.getStatus());
        assertEquals(7, result.getItems().get(0).getGsssrApprovedQty());
        assertEquals(RequestStatus.PARTIALLY_APPROVED_BY_GSSSR, source1.getStatus());
    }

    @Test
    void rejectReturnsOriginalsToPendingIetwAndDoesNotNotifyDepartments() {
        when(requestRepository.findById(10L)).thenReturn(Optional.of(mergedRequest));
        when(requestRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(source1, source2));
        when(requestRepository.save(any(Request.class))).thenAnswer(inv -> inv.getArgument(0));

        Request result = approvalService.decide(10L, RequestStatus.REJECTED_BY_GSSSR, Map.of(), "Revise", gsssrUser);

        assertEquals(RequestStatus.REJECTED_BY_GSSSR, result.getStatus());
        assertEquals(0, result.getItems().get(0).getGsssrApprovedQty());
        assertEquals(RequestStatus.PENDING_IETW, source1.getStatus());
        assertEquals(RequestStatus.PENDING_IETW, source2.getStatus());
        verify(notificationService).notifyRole(eq(Role.IETW), anyString(), anyString());
        verify(notificationService, never()).notifyDepartment(anyLong(), anyString(), anyString());
    }
}
