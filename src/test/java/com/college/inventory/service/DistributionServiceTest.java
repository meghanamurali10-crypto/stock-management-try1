package com.college.inventory.service;

import com.college.inventory.dto.DepartmentAllocation;
import com.college.inventory.dto.ItemDistributionPlan;
import com.college.inventory.entity.*;
import com.college.inventory.entity.enums.RequestStatus;
import com.college.inventory.entity.enums.Role;
import com.college.inventory.entity.enums.UserStatus;
import com.college.inventory.exception.InsufficientStockException;
import com.college.inventory.repository.DepartmentInventoryRepository;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DistributionServiceTest {

    @Mock
    private RequestRepository requestRepository;
    @Spy
    private RequestService requestService = new RequestService(null, null, null, null);
    @Mock
    private StockService stockService;
    @Mock
    private DepartmentInventoryRepository departmentInventoryRepository;
    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private DistributionService distributionService;

    private Department adminDept;
    private Department cseDept;
    private Department eceDept;
    private Department mechDept;
    private User ietwUser;
    private Item item;
    private Request source1;
    private Request source2;
    private Request source3;
    private Request mergedRequest;

    @BeforeEach
    void setUp() {
        adminDept = Department.builder().id(1L).code("ADMIN").name("Admin").isAdminDepartment(true).build();
        cseDept = Department.builder().id(2L).code("CSE").name("CSE").isAdminDepartment(false).build();
        eceDept = Department.builder().id(3L).code("ECE").name("ECE").isAdminDepartment(false).build();
        mechDept = Department.builder().id(4L).code("MECH").name("MECH").isAdminDepartment(false).build();
        ietwUser = User.builder().id(20L).username("ietw").role(Role.IETW).status(UserStatus.ACTIVE).department(adminDept).build();
        item = Item.builder().id(100L).code("STAT-001").name("A4 Paper").quantity(50).build();

        source1 = Request.builder().id(1L).requestNo("REQ-1").department(cseDept).status(RequestStatus.APPROVED_BY_GSSSR).build();
        source2 = Request.builder().id(2L).requestNo("REQ-2").department(eceDept).status(RequestStatus.APPROVED_BY_GSSSR).build();
        source3 = Request.builder().id(3L).requestNo("REQ-3").department(mechDept).status(RequestStatus.APPROVED_BY_GSSSR).build();

        mergedRequest = Request.builder()
            .id(10L)
            .requestNo("CONS-1")
            .department(adminDept)
            .status(RequestStatus.APPROVED_BY_GSSSR)
            .sourceRequestIds("1,2,3")
            .build();
    }

    @Test
    void equalSplitDistributesEvenly() {
        source1.getItems().add(RequestItem.builder().request(source1).item(item).requestedQty(4).issuedQty(0).build());
        source2.getItems().add(RequestItem.builder().request(source2).item(item).requestedQty(4).issuedQty(0).build());
        mergedRequest.setSourceRequestIds("1,2");
        mergedRequest.getItems().add(RequestItem.builder().request(mergedRequest).item(item).requestedQty(8).gsssrApprovedQty(8).issuedQty(0).build());

        when(requestRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(source1, source2));

        List<ItemDistributionPlan> plans = distributionService.computeProposedSplit(mergedRequest, Map.of(100L, 8));
        assertEquals(4, plans.get(0).getAllocations().get(0).getAllocatedQty());
        assertEquals(4, plans.get(0).getAllocations().get(1).getAllocatedQty());
    }

    @Test
    void largestRemainderDistributesWholeNumbersProportionally() {
        // Requested: CSE=3, ECE=3, MECH=2 (total=8), Approved=5
        // Exact quotas: CSE=1.875 (rem 7/8), ECE=1.875 (rem 7/8), MECH=1.25 (rem 2/8)
        // Floors sum to 3; leftover 2 go to CSE and ECE -> 2, 2, 1
        source1.getItems().add(RequestItem.builder().request(source1).item(item).requestedQty(3).issuedQty(0).build());
        source2.getItems().add(RequestItem.builder().request(source2).item(item).requestedQty(3).issuedQty(0).build());
        source3.getItems().add(RequestItem.builder().request(source3).item(item).requestedQty(2).issuedQty(0).build());
        mergedRequest.getItems().add(RequestItem.builder().request(mergedRequest).item(item).requestedQty(8).gsssrApprovedQty(5).issuedQty(0).build());

        when(requestRepository.findAllById(List.of(1L, 2L, 3L))).thenReturn(List.of(source1, source2, source3));

        List<ItemDistributionPlan> plans = distributionService.computeProposedSplit(mergedRequest, Map.of(100L, 5));
        List<DepartmentAllocation> allocs = plans.get(0).getAllocations();

        assertEquals(2, allocs.get(0).getAllocatedQty());
        assertEquals(2, allocs.get(1).getAllocatedQty());
        assertEquals(1, allocs.get(2).getAllocatedQty());
        assertEquals(5, allocs.stream().mapToInt(DepartmentAllocation::getAllocatedQty).sum());
    }

    @Test
    void ietwCanAdjustSplitAndIssueStock() {
        source1.getItems().add(RequestItem.builder().request(source1).item(item).requestedQty(5).issuedQty(0).build());
        source2.getItems().add(RequestItem.builder().request(source2).item(item).requestedQty(5).issuedQty(0).build());
        mergedRequest.setSourceRequestIds("1,2");
        mergedRequest.setStatus(RequestStatus.PARTIALLY_APPROVED_BY_GSSSR);
        mergedRequest.getItems().add(RequestItem.builder().request(mergedRequest).item(item).requestedQty(10).gsssrApprovedQty(6).issuedQty(0).build());

        when(requestRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(source1, source2));
        when(requestRepository.findById(10L)).thenReturn(Optional.of(mergedRequest));
        when(departmentInventoryRepository.findById(any())).thenReturn(Optional.empty());
        when(departmentInventoryRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(requestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        List<ItemDistributionPlan> plans = distributionService.computeProposedSplit(mergedRequest, Map.of(100L, 6));
        distributionService.adjustSplit(plans, Map.of(100L, Map.of(2L, 4, 3L, 2)));

        Request issued = distributionService.issueStock(10L, plans, ietwUser);
        assertEquals(RequestStatus.ISSUED, issued.getStatus());
        verify(stockService).recordSystemOutwardForIssue(eq(100L), eq(4), anyString(), eq(ietwUser));
        verify(stockService).recordSystemOutwardForIssue(eq(100L), eq(2), anyString(), eq(ietwUser));
        verify(departmentInventoryRepository, times(2)).save(any(DepartmentInventory.class));
    }

    @Test
    void insufficientCentralStockAbortsIssue() {
        source1.getItems().add(RequestItem.builder().request(source1).item(item).requestedQty(5).issuedQty(0).build());
        mergedRequest.setSourceRequestIds("1");
        mergedRequest.getItems().add(RequestItem.builder().request(mergedRequest).item(item).requestedQty(5).gsssrApprovedQty(5).issuedQty(0).build());

        when(requestRepository.findById(10L)).thenReturn(Optional.of(mergedRequest));
        when(requestRepository.findAllById(List.of(1L))).thenReturn(List.of(source1));
        doThrow(new InsufficientStockException("Insufficient stock"))
            .when(stockService).recordSystemOutwardForIssue(eq(100L), eq(5), anyString(), eq(ietwUser));

        ItemDistributionPlan plan = ItemDistributionPlan.builder()
            .itemId(100L)
            .itemCode("STAT-001")
            .approvedQty(5)
            .allocations(List.of(DepartmentAllocation.builder()
                .sourceRequestId(1L)
                .departmentId(2L)
                .departmentCode("CSE")
                .requestedQty(5)
                .allocatedQty(5)
                .build()))
            .build();

        assertThrows(InsufficientStockException.class,
            () -> distributionService.issueStock(10L, List.of(plan), ietwUser));
        verify(departmentInventoryRepository, never()).save(any());
    }
}
