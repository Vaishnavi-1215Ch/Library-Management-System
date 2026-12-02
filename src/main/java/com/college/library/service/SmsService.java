package com.college.library.service;

import java.time.LocalDate;

public interface SmsService {

    boolean isEnabled();

    void sendBookReturnReminder(String mobileNumber, String memberName, String bookTitle, LocalDate dueDate);
}
