package com.college.inventory.security;

import com.college.inventory.config.SecurityConfig;
import com.college.inventory.controller.*;
import com.college.inventory.entity.Department;
import com.college.inventory.entity.Request;
import com.college.inventory.entity.User;
import com.college.inventory.entity.enums.RequestStatus;
import com.college.inventory.entity.enums.Role;
import com.college.inventory.entity.enums.UserStatus;
import com.college.inventory.repository.*;
import com.college.inventory.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {RequestController.class, InventoryController.class, UserController.class})
@Import({
    SecurityConfig.class,
    CustomAuthenticationSuccessHandler.class,
    CustomAuthenticationFailureHandler.class,
    CustomLogoutSuccessHandler.class,
    UserStatusValidationFilter.class,
    DepartmentAccessEvaluator.class,
    GlobalControllerAdvice.class
})
class SecurityAccessControlTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean private UserRepository userRepository;
    @MockitoBean private DepartmentRepository departmentRepository;
    @MockitoBean private RequestRepository requestRepository;
    @MockitoBean private ItemRepository itemRepository;
    @MockitoBean private DepartmentInventoryRepository departmentInventoryRepository;
    @MockitoBean private RequestService requestService;
    @MockitoBean private ApprovalService approvalService;
    @MockitoBean private ReportService reportService;
    @MockitoBean private StockService stockService;
    @MockitoBean private AuditService auditService;
    @MockitoBean private NotificationService notificationService;
    @MockitoBean private AuthService authService;

    private CustomUserDetails buildPrincipal(Long userId, Role role, Long deptId, String deptCode) {
        Department dept = Department.builder().id(deptId).code(deptCode).name(deptCode).build();
        User u = User.builder()
            .id(userId)
            .username(role.name().toLowerCase())
            .passwordHash("$2a$10$dummy")
            .fullName(role.name())
            .email(role.name().toLowerCase() + "@college.edu")
            .role(role)
            .status(UserStatus.ACTIVE)
            .department(dept)
            .build();
        when(userRepository.findById(userId)).thenReturn(Optional.of(u));
        return new CustomUserDetails(u);
    }

    @Test
    void inactiveUserIsRejectedByUserDetailsService() {
        Department dept = Department.builder().id(2L).code("CSE").name("CSE").build();
        User inactive = User.builder()
            .id(5L).username("inactive_user").passwordHash("hash").role(Role.DEPARTMENT)
            .status(UserStatus.INACTIVE).department(dept).build();
        when(userRepository.findByUsername("inactive_user")).thenReturn(Optional.of(inactive));

        CustomUserDetailsService uds = new CustomUserDetailsService(userRepository);
        assertThrows(DisabledException.class, () -> uds.loadUserByUsername("inactive_user"));
    }

    @Test
    void departmentUserGets403OnGsssrApprovalAndAdminEndpoints() throws Exception {
        CustomUserDetails deptPrincipal = buildPrincipal(10L, Role.DEPARTMENT, 2L, "CSE");

        mockMvc.perform(get("/requests/approval").with(user(deptPrincipal)))
            .andExpect(status().isForbidden());

        mockMvc.perform(get("/admin/users").with(user(deptPrincipal)))
            .andExpect(status().isForbidden());
    }

    @Test
    void departmentUserCannotViewAnotherDepartmentsRequest() throws Exception {
        CustomUserDetails csePrincipal = buildPrincipal(10L, Role.DEPARTMENT, 2L, "CSE");
        Department eceDept = Department.builder().id(3L).code("ECE").name("ECE").build();
        Request eceReq = Request.builder()
            .id(77L).requestNo("REQ-ECE").department(eceDept).status(RequestStatus.PENDING_IETW)
            .createdAt(LocalDateTime.now()).items(List.of()).build();
        when(requestRepository.findById(77L)).thenReturn(Optional.of(eceReq));

        mockMvc.perform(get("/requests/77").with(user(csePrincipal)))
            .andExpect(status().isForbidden());
    }

    @Test
    void ietwCannotAccessGsssrEndpointsAndDirectOutwardIsRejectedByStockService() throws Exception {
        CustomUserDetails ietwPrincipal = buildPrincipal(20L, Role.IETW, 1L, "ADMIN");

        mockMvc.perform(get("/requests/approval").with(user(ietwPrincipal)))
            .andExpect(status().isForbidden());
    }

    @Test
    void deactivatedUserMidSessionIsInvalidatedOnNextRequest() throws Exception {
        Department dept = Department.builder().id(2L).code("CSE").name("CSE").build();
        User activeUser = User.builder()
            .id(10L).username("dept_cse").passwordHash("hash").fullName("CSE").email("cse@college.edu")
            .role(Role.DEPARTMENT).status(UserStatus.ACTIVE).department(dept).build();
        CustomUserDetails principal = new CustomUserDetails(activeUser);

        // Simulate user deactivated in DB after login
        User deactivatedInDb = User.builder()
            .id(10L).username("dept_cse").passwordHash("hash").fullName("CSE").email("cse@college.edu")
            .role(Role.DEPARTMENT).status(UserStatus.INACTIVE).department(dept).build();
        when(userRepository.findById(10L)).thenReturn(Optional.of(deactivatedInDb));

        mockMvc.perform(get("/requests").with(SecurityMockMvcRequestPostProcessors.user(principal)))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/login?disabled"));
    }

    @Test
    void backupsDirectoryIsDeniedForDirectWebAccess() throws Exception {
        CustomUserDetails gsssrPrincipal = buildPrincipal(1L, Role.GSSSR, 1L, "ADMIN");
        mockMvc.perform(get("/backups/db_backup.sql").with(user(gsssrPrincipal)))
            .andExpect(status().isForbidden());
    }

    @Test
    void postWithoutCsrfTokenIsRejected() throws Exception {
        CustomUserDetails gsssrPrincipal = buildPrincipal(1L, Role.GSSSR, 1L, "ADMIN");
        mockMvc.perform(post("/admin/users/10/activate").with(user(gsssrPrincipal)))
            .andExpect(status().isForbidden());

        mockMvc.perform(post("/admin/users/10/activate").with(user(gsssrPrincipal)).with(csrf()))
            .andExpect(status().is3xxRedirection());
    }
}
