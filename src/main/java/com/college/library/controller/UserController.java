package com.college.library.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.college.library.controller.form.UserUpdateForm;
import com.college.library.controller.view.UserView;
import com.college.library.entity.User;
import com.college.library.service.UserService;

import jakarta.validation.Valid;

@Controller
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    @GetMapping("/users")
    public String listUsers(Model model) {
        model.addAttribute("users", userService.listUsers().stream().map(UserView::from).toList());
        return "users/list";
    }

    @GetMapping("/users/{id}")
    public String userDetails(@PathVariable Long id, Authentication authentication, Model model) {
        User user = userService.getUserById(id);
        ControllerAuthorization.requireSelfOrStaff(user, authentication);
        model.addAttribute("user", UserView.from(user));
        return "users/detail";
    }

    @GetMapping("/users/{id}/edit")
    public String editUserForm(
            @PathVariable Long id,
            Authentication authentication,
            Model model
    ) {
        User user = userService.getUserById(id);
        ControllerAuthorization.requireSelfOrStaff(user, authentication);
        model.addAttribute("userForm", toForm(user));
        model.addAttribute("userId", id);
        return "users/form";
    }

    @PostMapping("/users/{id}/edit")
    public String updateUser(
            @PathVariable Long id,
            Authentication authentication,
            @Valid @ModelAttribute("userForm") UserUpdateForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        User existingUser = userService.getUserById(id);
        ControllerAuthorization.requireSelfOrStaff(existingUser, authentication);
        if (bindingResult.hasErrors()) {
            model.addAttribute("userId", id);
            return "users/form";
        }

        User updatedDetails = new User();
        updatedDetails.setFullName(form.getFullName());
        updatedDetails.setEmail(form.getEmail());
        updatedDetails.setPhone(form.getPhone());
        try {
            userService.updateUser(id, updatedDetails);
            redirectAttributes.addFlashAttribute("success", "User details updated.");
            return "redirect:/users/" + id;
        } catch (IllegalArgumentException | IllegalStateException exception) {
            bindingResult.reject("user", exception.getMessage());
            model.addAttribute("userId", id);
            return "users/form";
        }
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    @PostMapping("/users/{id}/deactivate")
    public String deactivateUser(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            userService.deactivateUser(id);
            redirectAttributes.addFlashAttribute("success", "User deactivated.");
        } catch (IllegalStateException exception) {
            redirectAttributes.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/users/" + id;
    }

    private static UserUpdateForm toForm(User user) {
        UserUpdateForm form = new UserUpdateForm();
        form.setFullName(user.getFullName());
        form.setEmail(user.getEmail());
        form.setPhone(user.getPhone());
        return form;
    }
}
