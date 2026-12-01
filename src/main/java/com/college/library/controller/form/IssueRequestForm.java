package com.college.library.controller.form;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public class IssueRequestForm {

    @NotNull
    @Positive
    private Long userId;

    @NotNull
    @Positive
    private Long bookId;

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Long getBookId() {
        return bookId;
    }

    public void setBookId(Long bookId) {
        this.bookId = bookId;
    }
}
