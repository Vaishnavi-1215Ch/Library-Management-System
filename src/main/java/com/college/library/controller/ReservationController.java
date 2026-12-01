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

import com.college.library.controller.form.ReservationForm;
import com.college.library.controller.form.ReservationStatusForm;
import com.college.library.entity.ReservationStatus;
import com.college.library.service.ReservationService;
import com.college.library.service.UserService;

import jakarta.validation.Valid;

@Controller
public class ReservationController {

    private final ReservationService reservationService;
    private final UserService userService;

    public ReservationController(ReservationService reservationService, UserService userService) {
        this.reservationService = reservationService;
        this.userService = userService;
    }

    @GetMapping("/reservations")
    public String listReservations(Authentication authentication, Model model) {
        model.addAttribute("reservations", ControllerAuthorization.isStaff(authentication)
                ? reservationService.listReservations()
                : reservationService.findReservationsByUser(
                        userService.getUserByEmail(authentication.getName()).getId()));
        model.addAttribute("reservationForm", new ReservationForm());
        model.addAttribute("reservationStatusForm", new ReservationStatusForm());
        model.addAttribute("reservationStatuses", new ReservationStatus[] {
                ReservationStatus.FULFILLED,
                ReservationStatus.CANCELLED
        });
        return "reservations/list";
    }

    @PreAuthorize("hasRole('MEMBER')")
    @PostMapping("/reservations")
    public String reserveBook(
            @Valid @ModelAttribute("reservationForm") ReservationForm form,
            BindingResult bindingResult,
            Authentication authentication,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("reservations", reservationService.findReservationsByUser(
                    userService.getUserByEmail(authentication.getName()).getId()));
            model.addAttribute("reservationStatusForm", new ReservationStatusForm());
            model.addAttribute("reservationStatuses", new ReservationStatus[] {
                    ReservationStatus.FULFILLED,
                    ReservationStatus.CANCELLED
            });
            return "reservations/list";
        }
        try {
            reservationService.reserveBook(
                    userService.getUserByEmail(authentication.getName()).getId(),
                    form.getBookId());
            redirectAttributes.addFlashAttribute("success", "Reservation created.");
            return "redirect:/reservations";
        } catch (IllegalArgumentException | IllegalStateException exception) {
            bindingResult.reject("reservation", exception.getMessage());
            model.addAttribute("reservations", reservationService.findReservationsByUser(
                    userService.getUserByEmail(authentication.getName()).getId()));
            model.addAttribute("reservationStatusForm", new ReservationStatusForm());
            model.addAttribute("reservationStatuses", new ReservationStatus[] {
                    ReservationStatus.FULFILLED,
                    ReservationStatus.CANCELLED
            });
            return "reservations/list";
        }
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    @PostMapping("/reservations/{id}/status")
    public String updateStatus(
            @PathVariable Long id,
            @Valid @ModelAttribute("reservationStatusForm") ReservationStatusForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("reservations", reservationService.listReservations());
            model.addAttribute("reservationForm", new ReservationForm());
            model.addAttribute("reservationStatuses", new ReservationStatus[] {
                    ReservationStatus.FULFILLED,
                    ReservationStatus.CANCELLED
            });
            model.addAttribute("error", bindingResult.getAllErrors().get(0).getDefaultMessage());
            return "reservations/list";
        }
        try {
            reservationService.updateReservationStatus(id, form.getStatus());
            redirectAttributes.addFlashAttribute("success", "Reservation status updated.");
            return "redirect:/reservations";
        } catch (IllegalArgumentException | IllegalStateException exception) {
            bindingResult.reject("reservation", exception.getMessage());
            model.addAttribute("reservations", reservationService.listReservations());
            model.addAttribute("reservationForm", new ReservationForm());
            model.addAttribute("reservationStatuses", new ReservationStatus[] {
                    ReservationStatus.FULFILLED,
                    ReservationStatus.CANCELLED
            });
            model.addAttribute("error", exception.getMessage());
            return "reservations/list";
        }
    }
}
