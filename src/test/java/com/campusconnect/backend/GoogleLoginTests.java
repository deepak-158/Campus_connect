package com.campusconnect.backend;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @IsolatedDatabase
class GoogleLoginTests {
    @Autowired MockMvc mvc;
    @Autowired Users users;
    private static final String CLIENT = "example.apps.googleusercontent.com";
    @org.springframework.test.context.DynamicPropertySource
    static void configure(org.springframework.test.context.DynamicPropertyRegistry props) {
        props.add("google.client-id", () -> CLIENT);
    }
    @MockitoBean JwtDecoder decoder;

    @Test void firstLoginAsksForRoleAndNextLoginKeepsIt() throws Exception {
        String subject = UUID.randomUUID().toString();
        String email = subject + "@gmail.com";
        mvc.perform(get("/api/auth/config")).andExpect(jsonPath("$.googleClientId").value(CLIENT));
        var token = Jwt.withTokenValue("example").header("alg", "RS256")
            .issuer("https://accounts.google.com").subject(subject).audience(java.util.List.of(CLIENT))
            .expiresAt(Instant.now().plusSeconds(120)).claim("email", email).claim("email_verified", true)
            .claim("picture", "https://lh3.googleusercontent.com/a/test");
        when(decoder.decode("example")).thenReturn(token.build());
        var login = "{\"credential\":\"example\"}";
        mvc.perform(post("/api/auth/google").contentType("application/json").content(login)).andExpect(status().is(428));
        mvc.perform(post("/api/auth/google").contentType("application/json")
            .content("{\"credential\":\"example\",\"role\":\"DAY_SCHOLAR\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
        mvc.perform(post("/api/auth/google").contentType("application/json").content(login)).andExpect(status().isOk());
        User user = users.findByGoogleSubject(subject).orElseThrow();
        assertTrue(user.emailVerified);
        assertEquals("https://lh3.googleusercontent.com/a/test", user.getAvatar());
        assertFalse(user.hasStudentDetails());
        user.avatarImage = "upload";
        users.save(user);
        when(decoder.decode("example")).thenReturn(token.claim("picture", "https://lh4.googleusercontent.com/a/next").build());
        mvc.perform(post("/api/auth/google").contentType("application/json").content(login)).andExpect(status().isOk());
        var returning = users.findByGoogleSubject(subject).orElseThrow();
        assertEquals("https://lh4.googleusercontent.com/a/next", returning.googlePhoto);
        assertEquals("/api/images/upload", returning.getAvatar());
        assertEquals(Role.DAY_SCHOLAR, user.role);
        when(decoder.decode("example")).thenReturn(token.audience(java.util.List.of("different-client")).build());
        mvc.perform(post("/api/auth/google").contentType("application/json").content(login)).andExpect(status().isUnauthorized());
    }
}
