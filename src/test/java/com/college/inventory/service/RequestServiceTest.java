package com.college.inventory.service;

import com.college.inventory.dto.RequestItemInput;
import com.college.inventory.entity.*;
import com.college.inventory.entity.enums.RequestStatus;
import com.college.inventory.entity.enums.Role;
import com.college.inventory.entity.enums.UserStatus;
import com.college.inventory.exception.BusinessException;
import com.college.inventory.repository.DepartmentRepository;
import com.college.inventory.repository.ItemRepository;
import com.college.inventory.repository.RequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RequestServiceTest {

    @Mock
    private RequestRepository requestRepository;
    @Mock
    private DepartmentRepository departmentRepository;
    @Mock
    private ItemRepository itemRepository;
    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private RequestService requestService;

    private Department adminDept;
    private Department cseDept;
    private Department eceDept;
    private User cseUser;
    private User ietwUser;
    private Item paper;

    @BeforeEach
    void setUp() {
        adminDept = Department.builder().id(1L).code("ADMIN").name("Admin").isAdminDepartment(true).build();
        cseDept = Department.builder().id(2L).code("CSE").name("CSE").isAdminDepartment(false).build();
        eceDept = Department.builder().id(3L).code("ECE").name("ECE").isAdminDepartment(false).build();
        cseUser = User.builder().id(10L).username("dept_cse").role(Role.DEPARTMENT).status(UserStatus.ACTIVE).department(cseDept).build();
        ietwUser = User.builder().id(11L).username("ietw").role(Role.IETW).status(UserStatus.ACTIVE).department(adminDept).build();
        paper = Item.builder().id(100L).code("STAT-001").name("A4 Paper").quantity(50).unit("Ream").active(true).build();
    }

    @Test
    void createRequestSetsPendingIetw() {
        when(itemRepository.findById(100L)).thenReturn(Optional.of(paper));
        when(requestRepository.save(any(Request.class))).thenAnswer(inv -> inv.getArgument(0));

        Request created = requestService.createRequest(cseUser, List.of(new RequestItemInput(100L, 5)), "Monthly need");

        assertEquals(RequestStatus.PENDING_IETW, created.getStatus());
        assertEquals(cseDept, created.getDepartment());
        assertEquals(1, created.getItems().size());
        assertEquals(5, created.getItems().get(0).getRequestedQty());
    }

    @Test
    void consolidateAllPendingMergesIntoOneAdminRequestAndNotifiesGsssr() {
        Request r1 = Request.builder().id(1L).requestNo("REQ-1").department(cseDept).status(RequestStatus.PENDING_IETW).build();
        r1.getItems().add(RequestItem.builder().request(r1).item(paper).requestedQty(4).build());

        Request r2 = Request.builder().id(2L).requestNo("REQ-2").department(eceDept).status(RequestStatus.PENDING_IETW).build();
        r2.getItems().add(RequestItem.builder().request(r2).item(paper).requestedQty(6).build());

        when(requestRepository.findPendingRequestsForConsolidation()).thenReturn(List.of(r1, r2));
        when(departmentRepository.findByIsAdminDepartmentTrue()).thenReturn(Optional.of(adminDept));
        when(requestRepository.save(any(Request.class))).thenAnswer(inv -> inv.getArgument(0));

        Request merged = requestService.consolidateAllPending(ietwUser);

        assertEquals(RequestStatus.CONSOLIDATED_BY_IETW, merged.getStatus());
        assertEquals(adminDept, merged.getDepartment());
        assertEquals("1,2", merged.getSourceRequestIds());
        assertEquals(1, merged.getItems().size());
        assertEquals(10, merged.getItems().get(0).getRequestedQty());
        assertEquals(10, merged.getItems().get(0).getIetwRecommendedQty());

        assertEquals(RequestStatus.CONSOLIDATED, r1.getStatus());
        assertEquals(RequestStatus.CONSOLIDATED, r2.getStatus());
        verify(notificationService).notifyRole(eq(Role.GSSSR), anyString(), anyString());
    }

    @Test
    void consolidateAllPendingThrowsWhenNoPendingRequests() {
        when(requestRepository.findPendingRequestsForConsolidation()).thenReturn(List.of());

        assertThrows(BusinessException.class, () -> requestService.consolidateAllPending(ietwUser));
        verify(requestRepository, never()).save(any());
    }

    @Test
    void visibleStatusHidesRejectionFromDepartment() {
        Request req = Request.builder().status(RequestStatus.REJECTED_BY_GSSSR).build();
        assertEquals("Pending", requestService.getVisibleStatus(req, Role.DEPARTMENT));
        assertEquals("REJECTED_BY_GSSSR", requestService.getVisibleStatus(req, Role.IETW));
        assertEquals("REJECTED_BY_GSSSR", requestService.getVisibleStatus(req, Role.GSSSR));
    }
}
