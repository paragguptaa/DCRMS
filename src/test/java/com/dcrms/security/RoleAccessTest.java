package com.dcrms.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies the role-based path restrictions in SecurityConfig still hold with the new
 * /admin/analytics, /files/**, and /citizen/complaint/** endpoints added on top of them -
 * i.e. that the new features didn't accidentally widen access.
 */
@SpringBootTest
@AutoConfigureMockMvc
class RoleAccessTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void anonymousUser_isRedirectedToLogin_forProtectedPaths() throws Exception {
        mockMvc.perform(get("/citizen/dashboard")).andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/staff/dashboard")).andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/admin/dashboard")).andExpect(status().is3xxRedirection());
    }

    @Test
    @WithMockUser(username = "rahul", roles = "CITIZEN")
    void citizen_cannotAccessAdminOrStaffPaths() throws Exception {
        mockMvc.perform(get("/admin/dashboard")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/analytics")).andExpect(status().isForbidden());
        mockMvc.perform(get("/staff/dashboard")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "staff_water", roles = "STAFF")
    void staff_cannotAccessAdminPaths() throws Exception {
        mockMvc.perform(get("/admin/dashboard")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/analytics")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/users")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "staff_water", roles = "STAFF")
    void staff_canAccessOwnDashboard() throws Exception {
        mockMvc.perform(get("/staff/dashboard")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void admin_canAccessAnalyticsDashboard() throws Exception {
        mockMvc.perform(get("/admin/analytics")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "rahul", roles = "CITIZEN")
    void citizen_canAccessOwnDashboard() throws Exception {
        mockMvc.perform(get("/citizen/dashboard")).andExpect(status().isOk());
    }
}
