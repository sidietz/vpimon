package de.oberamsystems.vpimon.web;

import de.oberamsystems.vpimon.security.VpimonUserDetails;
import de.oberamsystems.vpimon.user.AppUser;
import de.oberamsystems.vpimon.user.UserManagementException;
import de.oberamsystems.vpimon.user.UserManagementService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/account")
@RequiredArgsConstructor
public class AccountController {

    private final UserManagementService userManagementService;

    @GetMapping
    public String showAccount(@AuthenticationPrincipal VpimonUserDetails principal, Model model) {
        AppUser user = userManagementService.getUserById(principal.getUserId());
        model.addAttribute("account", user);
        return "account";
    }

    @PostMapping("/password")
    public String changePassword(
            @AuthenticationPrincipal VpimonUserDetails principal,
            @RequestParam(name = "currentPassword", defaultValue = "") String currentPassword,
            @RequestParam(name = "newPassword", defaultValue = "") String newPassword,
            @RequestParam(name = "confirmPassword", defaultValue = "") String confirmPassword,
            RedirectAttributes redirectAttributes) {
        try {
            userManagementService.changePassword(
                    principal.getUserId(), currentPassword, newPassword, confirmPassword);
            redirectAttributes.addFlashAttribute("successMessage", "Your password has been updated.");
        } catch (UserManagementException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/account";
    }

    @PostMapping("/delete")
    public String deleteAccount(
            @AuthenticationPrincipal VpimonUserDetails principal,
            @RequestParam(name = "currentPassword", defaultValue = "") String currentPassword,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {
        try {
            userManagementService.deleteOwnAccount(principal.getUserId(), currentPassword);
            SecurityContextHolder.clearContext();
            HttpSession session = request.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            return "redirect:/?accountDeleted";
        } catch (UserManagementException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/account";
        }
    }
}
