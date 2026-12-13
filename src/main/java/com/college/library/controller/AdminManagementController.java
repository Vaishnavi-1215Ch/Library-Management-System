package com.college.library.controller;

import java.util.List;
import java.util.Objects;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.college.library.controller.form.AdminCreateForm;
import com.college.library.controller.form.AdminPasswordResetForm;
import com.college.library.controller.view.UserView;
import com.college.library.service.UserService;

import jakarta.validation.Valid;

@Controller
@RequestMapping("/admin/admins")
@PreAuthorize("hasRole('ADMIN')")
public class AdminManagementController {

    private final UserService userService;

    public AdminManagementController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public String listAdmins(Authentication authentication, Model model) {
        AdminCreateForm form = new AdminCreateForm();
        model.addAttribute("adminForm", form);
        addAdminAccounts(model, authentication.getName());
        return "admin/admins";
    }

    @PostMapping
    public String createAdmin(
            Authentication authentication,
            @Valid @ModelAttribute("adminForm") AdminCreateForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (!Objects.equals(form.getPassword(), form.getConfirmPassword())) {
            bindingResult.rejectValue("confirmPassword", "password.mismatch", "Passwords do not match.");
        }
        if (bindingResult.hasErrors()) {
            clearPasswords(form);
            addAdminAccounts(model, authentication.getName());
            return "admin/admins";
        }

        try {
            userService.createAdmin(form.getFullName(), form.getEmail(), form.getPassword());
        } catch (DataIntegrityViolationException exception) {
            clearPasswords(form);
            bindingResult.reject("admin", "An account with this email already exists.");
            addAdminAccounts(model, authentication.getName());
            return "admin/admins";
        } catch (IllegalArgumentException | IllegalStateException exception) {
            clearPasswords(form);
            bindingResult.reject("admin", exception.getMessage());
            addAdminAccounts(model, authentication.getName());
            return "admin/admins";
        }

        redirectAttributes.addFlashAttribute("success", "Admin account created successfully.");
        return "redirect:/admin/admins";
    }

    @PostMapping("/{id}/deactivate")
    public String deactivateAdmin(
            @PathVariable Long id,
            Authentication authentication,
            RedirectAttributes redirectAttributes
    ) {
        try {
            userService.deactivateAdmin(id, authentication.getName());
            redirectAttributes.addFlashAttribute("success", "Admin account deactivated.");
        } catch (IllegalArgumentException | IllegalStateException exception) {
            redirectAttributes.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/admin/admins";
    }

    @GetMapping("/{id}/password")
    public String resetAdminPasswordForm(
            @PathVariable Long id,
            Authentication authentication,
            Model model
    ) {
        model.addAttribute("admin", UserView.from(userService.getAdminForPasswordReset(id, authentication.getName())));
        model.addAttribute("passwordForm", new AdminPasswordResetForm());
        return "admin/reset-password";
    }

    @PostMapping("/{id}/password")
    public String resetAdminPassword(
            @PathVariable Long id,
            Authentication authentication,
            @Valid @ModelAttribute("passwordForm") AdminPasswordResetForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (!Objects.equals(form.getPassword(), form.getConfirmPassword())) {
            bindingResult.rejectValue("confirmPassword", "password.mismatch", "Passwords do not match.");
        }
        if (bindingResult.hasErrors()) {
            clearPasswords(form);
            model.addAttribute("admin", UserView.from(
                    userService.getAdminForPasswordReset(id, authentication.getName())));
            return "admin/reset-password";
        }

        try {
            userService.resetAdminPassword(id, authentication.getName(), form.getPassword());
        } catch (IllegalArgumentException exception) {
            clearPasswords(form);
            bindingResult.reject("password", exception.getMessage());
            model.addAttribute("admin", UserView.from(
                    userService.getAdminForPasswordReset(id, authentication.getName())));
            return "admin/reset-password";
        }

        redirectAttributes.addFlashAttribute("success", "Admin password reset successfully.");
        return "redirect:/admin/admins";
    }

    private void addAdminAccounts(Model model, String currentAdminEmail) {
        List<UserView> admins = userService.listAdmins().stream().map(UserView::from).toList();
        model.addAttribute("admins", admins);
        model.addAttribute("activeAdminCount", admins.stream().filter(UserView::active).count());
        model.addAttribute("currentAdminEmail", currentAdminEmail);
    }

    private static void clearPasswords(AdminCreateForm form) {
        form.setPassword("");
        form.setConfirmPassword("");
    }

    private static void clearPasswords(AdminPasswordResetForm form) {
        form.setPassword("");
        form.setConfirmPassword("");
    }
}
