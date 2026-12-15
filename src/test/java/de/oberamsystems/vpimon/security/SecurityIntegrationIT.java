package de.oberamsystems.vpimon.security;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.oberamsystems.vpimon.AbstractIntegrationTest;
import de.oberamsystems.vpimon.user.AppUser;
import de.oberamsystems.vpimon.user.AppUserRepository;
import de.oberamsystems.vpimon.user.UserRole;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

class SecurityIntegrationIT extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    @Test
    void publicCalculatorAndLoginAreAccessibleWithSecurityHeaders() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sign In")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Content-Security-Policy", containsString("default-src 'self'")));

        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sign In to vpimon")));
    }

    @Test
    void failClosedProtectsUnmappedAndAdminRoutes() throws Exception {
        // Anonymous user redirected to /login for unmapped protected route & /admin/**
        mockMvc.perform(get("/history"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        mockMvc.perform(get("/admin/users"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        // ROLE_USER receives 403 Forbidden on /admin/**
        mockMvc.perform(get("/admin/users").with(user("user@example.com").roles("USER")))
                .andExpect(status().isForbidden());

        // ROLE_ADMIN passes authorization on /admin/** (404 until US05 adds /admin/users controller)
        mockMvc.perform(get("/admin/users").with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    void formLoginAuthenticatesVerifiedUserAndRejectsUnverifiedOrWrongPassword() throws Exception {
        upsertUser("verified-sec@example.com", "Verified-Pass-123!", UserRole.USER, true, true);
        upsertUser("unverified-sec@example.com", "Unverified-Pass-123!", UserRole.USER, false, true);

        // Verified user succeeds
        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "VERIFIED-SEC@example.com")
                        .param("password", "Verified-Pass-123!"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));

        // Wrong password fails
        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "verified-sec@example.com")
                        .param("password", "Wrong-Password!"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"));

        // Unverified account is blocked before first login
        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "unverified-sec@example.com")
                        .param("password", "Unverified-Pass-123!"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void logoutRequiresCsrfToken() throws Exception {
        mockMvc.perform(post("/logout").with(user("verified-sec@example.com").roles("USER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/logout").with(csrf()).with(user("verified-sec@example.com").roles("USER")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/?loggedOut"));
    }

    private void upsertUser(String email, String rawPassword, UserRole role, boolean verified, boolean enabled) {
        if (userRepository.existsByEmailIgnoreCase(email)) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now(getAppZoneId());
        AppUser u = new AppUser();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode(rawPassword));
        u.setRole(role);
        u.setEmailVerified(verified);
        u.setEnabled(enabled);
        u.setCreatedAt(now);
        u.setUpdatedAt(now);
        userRepository.save(u);
    }
}
