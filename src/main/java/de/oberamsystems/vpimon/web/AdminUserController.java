package de.oberamsystems.vpimon.web;

import de.oberamsystems.vpimon.security.VpimonUserDetails;
import de.oberamsystems.vpimon.user.UserManagementException;
import de.oberamsystems.vpimon.user.UserManagementService;
import de.oberamsystems.vpimon.user.UserRole;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final UserManagementService userManagementService;

    @GetMapping
    public String listUsers(@AuthenticationPrincipal VpimonUserDetails principal, Model model) {
        model.addAttribute("users", userManagementService.listAllUsers());
        model.addAttribute("roles", UserRole.values());
        model.addAttribute("currentAdminId", principal.getUserId());
        return "admin/users";
    }

    @PostMapping("/{id}/toggle-enabled")
    public String toggleEnabled(
            @PathVariable("id") UUID targetUserId,
            @RequestParam("enabled") boolean enabled,
            @AuthenticationPrincipal VpimonUserDetails principal,
            RedirectAttributes redirectAttributes) {
        try {
            userManagementService.setUserEnabled(targetUserId, enabled, principal.getUserId());
            redirectAttributes.addFlashAttribute(
                    "successMessage", enabled ? "User account enabled." : "User account disabled.");
        } catch (UserManagementException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/{id}/role")
    public String changeRole(
            @PathVariable("id") UUID targetUserId,
            @RequestParam("role") UserRole role,
            @AuthenticationPrincipal VpimonUserDetails principal,
            RedirectAttributes redirectAttributes) {
        try {
            userManagementService.changeUserRole(targetUserId, role, principal.getUserId());
            redirectAttributes.addFlashAttribute("successMessage", "User role updated to " + role.name() + ".");
        } catch (UserManagementException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/{id}/delete")
    public String deleteUser(
            @PathVariable("id") UUID targetUserId,
            @AuthenticationPrincipal VpimonUserDetails principal,
            RedirectAttributes redirectAttributes) {
        try {
            userManagementService.deleteUserByAdmin(targetUserId, principal.getUserId());
            redirectAttributes.addFlashAttribute("successMessage", "User account deleted.");
        } catch (UserManagementException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/users";
    }
}
