package com.college.library.controller.form;

import com.college.library.entity.ReservationStatus;

import jakarta.validation.constraints.NotNull;

public class ReservationStatusForm {

    @NotNull
    private ReservationStatus status;

    public ReservationStatus getStatus() {
        return status;
    }

    public void setStatus(ReservationStatus status) {
        this.status = status;
    }
}
