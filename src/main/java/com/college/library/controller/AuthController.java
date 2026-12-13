package com.college.library.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.college.library.controller.form.RegistrationForm;
import com.college.library.entity.User;
import com.college.library.service.UserService;

import jakarta.validation.Valid;

@Controller
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/login")
    public String login(Model model) {
        model.addAttribute("loginType", null);
        model.addAttribute("loginAction", "/login");
        model.addAttribute("loginTitle", "Sign in to your account");
        model.addAttribute("loginDescription", "Access your library account and dashboard.");
        return "auth/login";
    }

    @GetMapping("/login/admin")
    public String adminLogin(Model model) {
        model.addAttribute("loginType", "admin");
        model.addAttribute("loginAction", "/login/admin");
        model.addAttribute("loginTitle", "Admin Login");
        model.addAttribute("loginDescription", "Sign in to manage your campus library.");
        return "auth/login";
    }

    @GetMapping("/login/student")
    public String studentLogin(Model model) {
        model.addAttribute("loginType", "student");
        model.addAttribute("loginAction", "/login/student");
        model.addAttribute("loginTitle", "Student Login");
        model.addAttribute("loginDescription", "Sign in to access your loans and reservations.");
        return "auth/login";
    }

    @GetMapping("/register")
    public String registrationForm(Model model) {
        model.addAttribute("registrationForm", new RegistrationForm());
        return "auth/register";
    }

    @PostMapping("/register")
    public String register(
            @Valid @ModelAttribute("registrationForm") RegistrationForm form,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            form.setPassword("");
            return "auth/register";
        }

        User user = new User();
        user.setFullName(form.getFullName());
        user.setEmail(form.getEmail());
        user.setPassword(form.getPassword());
        user.setPhone(form.getPhone());
        try {
            userService.registerUser(user);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            form.setPassword("");
            bindingResult.reject("registration", exception.getMessage());
            return "auth/register";
        }

        redirectAttributes.addFlashAttribute("success", "Registration complete. You can now sign in.");
        return "redirect:/login";
    }
}
