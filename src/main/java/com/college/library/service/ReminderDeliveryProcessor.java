package com.college.library.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.college.library.entity.IssueRecord;
import com.college.library.entity.IssueStatus;
import com.college.library.entity.ReminderDelivery;
import com.college.library.repository.IssueRecordRepository;
import com.college.library.repository.ReminderDeliveryRepository;

@Service
public class ReminderDeliveryProcessor {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd MMM yyyy");

    private final IssueRecordRepository issueRecordRepository;
    private final ReminderDeliveryRepository reminderDeliveryRepository;
    private final JavaMailSender mailSender;
    private final SmsService smsService;
    private final String fromAddress;

    public ReminderDeliveryProcessor(
            IssueRecordRepository issueRecordRepository,
            ReminderDeliveryRepository reminderDeliveryRepository,
            JavaMailSender mailSender,
            SmsService smsService,
            @Value("${library.reminders.email.from:}") String fromAddress
    ) {
        this.issueRecordRepository = issueRecordRepository;
        this.reminderDeliveryRepository = reminderDeliveryRepository;
        this.mailSender = mailSender;
        this.smsService = smsService;
        this.fromAddress = fromAddress;
    }

    @Transactional
    public void sendEmail(Long deliveryId) {
        ReminderDelivery delivery = getDeliveryForUpdate(deliveryId);
        if (delivery.getEmailSentAt() != null) {
            return;
        }

        IssueRecord issueRecord = getCurrentUnreturnedIssue(delivery);
        if (issueRecord == null) {
            return;
        }
        if (issueRecord.getUser().getEmail() == null || issueRecord.getUser().getEmail().isBlank()) {
            throw new IllegalStateException("The member has no email address for the reminder.");
        }

        SimpleMailMessage message = new SimpleMailMessage();
        if (!fromAddress.isBlank()) {
            message.setFrom(fromAddress);
        }
        message.setTo(issueRecord.getUser().getEmail());
        message.setSubject("Book return reminder: " + issueRecord.getBook().getTitle());
        message.setText(emailBody(issueRecord));
        mailSender.send(message);

        delivery.setEmailSentAt(LocalDateTime.now());
        reminderDeliveryRepository.save(delivery);
    }

    @Transactional
    public void sendSms(Long deliveryId) {
        ReminderDelivery delivery = getDeliveryForUpdate(deliveryId);
        if (delivery.getSmsSentAt() != null || !smsService.isEnabled()) {
            return;
        }

        IssueRecord issueRecord = getCurrentUnreturnedIssue(delivery);
        if (issueRecord == null) {
            return;
        }
        smsService.sendBookReturnReminder(
                issueRecord.getUser().getPhone(),
                issueRecord.getUser().getFullName(),
                issueRecord.getBook().getTitle(),
                delivery.getDueDate()
        );

        delivery.setSmsSentAt(LocalDateTime.now());
        reminderDeliveryRepository.save(delivery);
    }

    private ReminderDelivery getDeliveryForUpdate(Long deliveryId) {
        return reminderDeliveryRepository.findByIdForUpdate(deliveryId)
                .orElseThrow(() -> new IllegalStateException(
                        "Reminder delivery record not found with id " + deliveryId + "."));
    }

    private IssueRecord getCurrentUnreturnedIssue(ReminderDelivery delivery) {
        IssueRecord issueRecord = issueRecordRepository.findByIdForUpdate(delivery.getIssueRecord().getId())
                .orElseThrow(() -> new IllegalStateException(
                        "Issue record not found for reminder delivery " + delivery.getId() + "."));
        if (issueRecord.getReturnDate() != null
                || (issueRecord.getStatus() != IssueStatus.ISSUED && issueRecord.getStatus() != IssueStatus.OVERDUE)
                || !delivery.getDueDate().equals(issueRecord.getDueDate())) {
            return null;
        }
        return issueRecord;
    }

    private static String emailBody(IssueRecord issueRecord) {
        return "Dear " + issueRecord.getUser().getFullName() + ",\n\n"
                + "This is a reminder to return \"" + issueRecord.getBook().getTitle() + "\". "
                + "Its due date is " + DATE_FORMAT.format(issueRecord.getDueDate()) + ".\n\n"
                + "Please return the book to the library. Thank you.";
    }
}
