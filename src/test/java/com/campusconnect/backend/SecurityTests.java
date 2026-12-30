package com.campusconnect.backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest @AutoConfigureMockMvc
@IsolatedDatabase
class SecurityTests {
    @Autowired MockMvc mvc;

    private String register(String role) {
        return "{\"name\":\"T\",\"email\":\"" + UUID.randomUUID() + "@test.local\",\"password\":\"password123\",\"role\":\"" + role + "\"}";
    }
    @Test void anonymousIsRejected() throws Exception {
        mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
    }
    @Test void nobodyCanRegisterAsAdmin() throws Exception {
        mvc.perform(post("/api/auth/register").contentType("application/json").content(register("ADMIN"))).andExpect(status().isBadRequest());
    }
    @Test void ordinaryUserCannotUseAdminApi() throws Exception {
        String body = mvc.perform(post("/api/auth/register").contentType("application/json").content(register("HOSTELLER")))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String token = body.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
        mvc.perform(get("/api/admin/stats").header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
    }
}
