package com.college.library.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumSet;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.college.library.entity.IssueRecord;
import com.college.library.entity.IssueStatus;
import com.college.library.entity.ReminderDelivery;
import com.college.library.repository.IssueRecordRepository;
import com.college.library.repository.ReminderDeliveryRepository;

@Component
public class BookReturnReminderScheduler {

    private static final Logger LOGGER = LoggerFactory.getLogger(BookReturnReminderScheduler.class);
    private static final ZoneId REMINDER_ZONE = ZoneId.of("Asia/Kolkata");
    private static final EnumSet<IssueStatus> ACTIVE_STATUSES =
            EnumSet.of(IssueStatus.ISSUED, IssueStatus.OVERDUE);

    private final IssueRecordRepository issueRecordRepository;
    private final ReminderDeliveryRepository reminderDeliveryRepository;
    private final ReminderDeliveryProcessor reminderDeliveryProcessor;

    public BookReturnReminderScheduler(
            IssueRecordRepository issueRecordRepository,
            ReminderDeliveryRepository reminderDeliveryRepository,
            ReminderDeliveryProcessor reminderDeliveryProcessor
    ) {
        this.issueRecordRepository = issueRecordRepository;
        this.reminderDeliveryRepository = reminderDeliveryRepository;
        this.reminderDeliveryProcessor = reminderDeliveryProcessor;
    }

    @Scheduled(cron = "${library.reminders.cron:0 0 9 * * *}", zone = "Asia/Kolkata")
    public void sendDailyReminders() {
        LocalDate today = LocalDate.now(REMINDER_ZONE);
        for (IssueRecord issueRecord : issueRecordRepository
                .findByDueDateLessThanEqualAndReturnDateIsNullAndStatusIn(today, ACTIVE_STATUSES)) {
            ReminderDelivery delivery;
            try {
                delivery = getOrCreateDelivery(issueRecord);
            } catch (RuntimeException exception) {
                LOGGER.error("Unable to create reminder delivery for issue {}.", issueRecord.getId(), exception);
                continue;
            }

            try {
                reminderDeliveryProcessor.sendEmail(delivery.getId());
            } catch (RuntimeException exception) {
                LOGGER.error("Email reminder failed for issue {}.", issueRecord.getId(), exception);
            }
            try {
                reminderDeliveryProcessor.sendSms(delivery.getId());
            } catch (RuntimeException exception) {
                LOGGER.error("SMS reminder failed for issue {}.", issueRecord.getId(), exception);
            }
        }
    }

    private ReminderDelivery getOrCreateDelivery(IssueRecord issueRecord) {
        return reminderDeliveryRepository.findByIssueRecordIdAndDueDate(issueRecord.getId(), issueRecord.getDueDate())
                .orElseGet(() -> createDelivery(issueRecord));
    }

    private ReminderDelivery createDelivery(IssueRecord issueRecord) {
        ReminderDelivery delivery = new ReminderDelivery();
        delivery.setIssueRecord(issueRecord);
        delivery.setDueDate(issueRecord.getDueDate());
        delivery.setCreatedAt(java.time.LocalDateTime.now(REMINDER_ZONE));
        try {
            return reminderDeliveryRepository.saveAndFlush(delivery);
        } catch (DataIntegrityViolationException exception) {
            return reminderDeliveryRepository
                    .findByIssueRecordIdAndDueDate(issueRecord.getId(), issueRecord.getDueDate())
                    .orElseThrow(() -> exception);
        }
    }
}
