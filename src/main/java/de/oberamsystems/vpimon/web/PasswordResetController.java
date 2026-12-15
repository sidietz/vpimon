package de.oberamsystems.vpimon.web;

import de.oberamsystems.vpimon.user.UserManagementException;
import de.oberamsystems.vpimon.user.UserManagementService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequiredArgsConstructor
public class PasswordResetController {

    private final UserManagementService userManagementService;

    @GetMapping("/forgot-password")
    public String showForgotPassword() {
        return "forgot-password";
    }

    @PostMapping("/forgot-password")
    public String handleForgotPassword(
            @RequestParam(name = "email", defaultValue = "") String email,
            Model model) {
        userManagementService.requestPasswordReset(email);
        model.addAttribute(
                "successMessage",
                "If an account exists for that email address, a password reset link has been sent.");
        return "forgot-password";
    }

    @GetMapping("/reset-password")
    public String showResetPassword(
            @RequestParam(name = "token", required = false) String token,
            Model model) {
        boolean valid = userManagementService.isResetTokenValid(token);
        model.addAttribute("token", token);
        model.addAttribute("tokenValid", valid);
        if (!valid) {
            model.addAttribute("errorMessage", "This password reset link is invalid or has expired.");
        }
        return "reset-password";
    }

    @PostMapping("/reset-password")
    public String handleResetPassword(
            @RequestParam(name = "token", defaultValue = "") String token,
            @RequestParam(name = "password", defaultValue = "") String password,
            @RequestParam(name = "confirmPassword", defaultValue = "") String confirmPassword,
            Model model) {
        try {
            userManagementService.resetPassword(token, password, confirmPassword);
            model.addAttribute("resetComplete", true);
            return "reset-password";
        } catch (UserManagementException ex) {
            model.addAttribute("token", token);
            model.addAttribute("tokenValid", userManagementService.isResetTokenValid(token));
            model.addAttribute("errorMessage", ex.getMessage());
            return "reset-password";
        }
    }
}
