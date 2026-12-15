package de.oberamsystems.vpimon.web;

import de.oberamsystems.vpimon.config.AuthProperties;
import de.oberamsystems.vpimon.user.UserManagementException;
import de.oberamsystems.vpimon.user.UserManagementService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

@Controller
@RequiredArgsConstructor
public class RegistrationController {

    private final UserManagementService userManagementService;
    private final AuthProperties authProperties;

    @GetMapping("/register")
    public String showRegister(Model model) {
        if (!authProperties.isRegistrationEnabled()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return "register";
    }

    @PostMapping("/register")
    public String handleRegister(
            @RequestParam(name = "email", defaultValue = "") String email,
            @RequestParam(name = "password", defaultValue = "") String password,
            @RequestParam(name = "confirmPassword", defaultValue = "") String confirmPassword,
            Model model) {
        if (!authProperties.isRegistrationEnabled()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        try {
            userManagementService.register(email, password, confirmPassword);
            model.addAttribute(
                    "successMessage",
                    "If your email is eligible for registration, a verification link has been sent. Please check your inbox before signing in.");
            return "register";
        } catch (UserManagementException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            model.addAttribute("email", email);
            return "register";
        }
    }

    @GetMapping("/verify-email")
    public String verifyEmail(@RequestParam(name = "token", required = false) String token, Model model) {
        try {
            userManagementService.verifyEmail(token);
            model.addAttribute("verified", true);
        } catch (UserManagementException ex) {
            model.addAttribute("verified", false);
            model.addAttribute("errorMessage", ex.getMessage());
        }
        return "verify-email";
    }

    @GetMapping("/resend-verification")
    public String showResendVerification() {
        return "resend-verification";
    }

    @PostMapping("/resend-verification")
    public String handleResendVerification(
            @RequestParam(name = "email", defaultValue = "") String email,
            Model model) {
        userManagementService.resendVerificationEmail(email);
        model.addAttribute(
                "successMessage",
                "If an unverified account exists for that email address, a new verification link has been sent.");
        return "resend-verification";
    }
}
