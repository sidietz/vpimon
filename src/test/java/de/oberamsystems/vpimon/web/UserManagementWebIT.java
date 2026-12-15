package de.oberamsystems.vpimon.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.oberamsystems.vpimon.AbstractIntegrationTest;
import de.oberamsystems.vpimon.mail.EmailService;
import de.oberamsystems.vpimon.security.VpimonUserDetails;
import de.oberamsystems.vpimon.user.AppUser;
import de.oberamsystems.vpimon.user.AppUserRepository;
import de.oberamsystems.vpimon.user.UserRole;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

class UserManagementWebIT extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private EmailService emailService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    @Test
    void publicRegistrationAndPasswordResetPagesRenderAndHandleSubmissions() throws Exception {
        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Create Account")));

        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("email", "web-signup@example.com")
                        .param("password", "WebSignupPass123!")
                        .param("confirmPassword", "WebSignupPass123!"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("verification link has been sent")));

        mockMvc.perform(get("/forgot-password"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Forgot Password")));

        mockMvc.perform(post("/forgot-password")
                        .with(csrf())
                        .param("email", "nonexistent-user@example.com"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("If an account exists for that email address")));
    }

    @Test
    void accountPageRequiresAuthenticationAndRendersDialogConfirmation() throws Exception {
        mockMvc.perform(get("/account"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        AppUser member = upsertVerifiedUser("web-account@example.com", "AccountPass1234!", UserRole.USER);
        VpimonUserDetails principal = new VpimonUserDetails(member);

        mockMvc.perform(get("/account").with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Account Settings")))
                .andExpect(content().string(containsString("data-bs-toggle=\"dialog\"")))
                .andExpect(content().string(not(containsString("<select"))));
    }

    @Test
    void adminUsersPageRequiresAdminRoleAndUsesBootstrapV6MenusAndDialogs() throws Exception {
        AppUser member = upsertVerifiedUser("web-regular@example.com", "RegularPass1234!", UserRole.USER);
        AppUser admin = upsertVerifiedUser("web-admin@example.com", "AdminWebPass123!", UserRole.ADMIN);

        mockMvc.perform(get("/admin/users").with(user(new VpimonUserDetails(member))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/admin/users").with(user(new VpimonUserDetails(admin))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("User Management")))
                .andExpect(content().string(containsString("web-regular@example.com")))
                .andExpect(content().string(containsString("data-bs-toggle=\"menu\"")))
                .andExpect(content().string(containsString("data-bs-toggle=\"dialog\"")))
                .andExpect(content().string(not(containsString("<select"))));
    }

    private AppUser upsertVerifiedUser(String email, String rawPassword, UserRole role) {
        return userRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            OffsetDateTime now = OffsetDateTime.now(getAppZoneId());
            AppUser u = new AppUser();
            u.setEmail(email);
            u.setPasswordHash(passwordEncoder.encode(rawPassword));
            u.setRole(role);
            u.setEmailVerified(true);
            u.setEnabled(true);
            u.setCreatedAt(now);
            u.setUpdatedAt(now);
            return userRepository.save(u);
        });
    }
}
