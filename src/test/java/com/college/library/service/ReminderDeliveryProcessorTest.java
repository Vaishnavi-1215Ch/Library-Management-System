package com.college.library.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import com.college.library.entity.Book;
import com.college.library.entity.IssueRecord;
import com.college.library.entity.IssueStatus;
import com.college.library.entity.ReminderDelivery;
import com.college.library.entity.User;
import com.college.library.repository.IssueRecordRepository;
import com.college.library.repository.ReminderDeliveryRepository;

@ExtendWith(MockitoExtension.class)
class ReminderDeliveryProcessorTest {

    @Mock
    private IssueRecordRepository issueRecordRepository;

    @Mock
    private ReminderDeliveryRepository reminderDeliveryRepository;

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private SmsService smsService;

    private ReminderDelivery delivery;
    private ReminderDeliveryProcessor processor;

    @BeforeEach
    void setUp() {
        delivery = createDelivery();
        processor = new ReminderDeliveryProcessor(
                issueRecordRepository, reminderDeliveryRepository, mailSender, smsService, "library@example.test");
        when(reminderDeliveryRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(delivery));
        lenient().when(issueRecordRepository.findByIdForUpdate(18L))
                .thenReturn(Optional.of(delivery.getIssueRecord()));
        lenient().when(reminderDeliveryRepository.save(delivery)).thenReturn(delivery);
    }

    @Test
    void successfulEmailIncludesMemberBookAndDueDateAndTracksDelivery() {
        processor.sendEmail(8L);

        ArgumentCaptor<SimpleMailMessage> messageCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(messageCaptor.capture());
        SimpleMailMessage message = messageCaptor.getValue();
        assertEquals("member@example.test", message.getTo()[0]);
        assertEquals("library@example.test", message.getFrom());
        org.junit.jupiter.api.Assertions.assertTrue(message.getText().contains("Riya Member"));
        org.junit.jupiter.api.Assertions.assertTrue(message.getText().contains("Distributed Systems"));
        org.junit.jupiter.api.Assertions.assertTrue(message.getText().contains("02 Dec 2026"));
        assertNotNull(delivery.getEmailSentAt());
        verify(reminderDeliveryRepository).save(delivery);
    }

    @Test
    void failedEmailIsNotRecordedAsSent() {
        doThrow(new MailSendException("SMTP unavailable"))
                .when(mailSender).send(any(SimpleMailMessage.class));

        assertThrows(MailSendException.class, () -> processor.sendEmail(8L));

        assertEquals(null, delivery.getEmailSentAt());
        verify(reminderDeliveryRepository, never()).save(any(ReminderDelivery.class));
    }

    @Test
    void successfulSmsIncludesMemberBookAndDueDateAndTracksDelivery() {
        when(smsService.isEnabled()).thenReturn(true);

        processor.sendSms(8L);

        verify(smsService).sendBookReturnReminder(
                "9876543210", "Riya Member", "Distributed Systems", LocalDate.of(2026, 12, 2));
        assertNotNull(delivery.getSmsSentAt());
        verify(reminderDeliveryRepository).save(delivery);
    }

    @Test
    void failedSmsIsNotRecordedAsSent() {
        when(smsService.isEnabled()).thenReturn(true);
        org.mockito.Mockito.doThrow(new IllegalStateException("MSG91 unavailable"))
                .when(smsService)
                .sendBookReturnReminder(any(), any(), any(), any());

        assertThrows(IllegalStateException.class, () -> processor.sendSms(8L));

        assertEquals(null, delivery.getSmsSentAt());
        verify(reminderDeliveryRepository, never()).save(any(ReminderDelivery.class));
    }

    @Test
    void failedSmsCanRetryWithoutResendingSuccessfulEmail() {
        delivery.setEmailSentAt(LocalDateTime.now());
        when(smsService.isEnabled()).thenReturn(true);
        org.mockito.Mockito.doThrow(new IllegalStateException("temporary MSG91 failure"))
                .doNothing()
                .when(smsService)
                .sendBookReturnReminder(any(), any(), any(), any());

        assertThrows(IllegalStateException.class, () -> processor.sendSms(8L));
        processor.sendEmail(8L);
        processor.sendSms(8L);

        verify(mailSender, never()).send(any(SimpleMailMessage.class));
        verify(smsService, times(2)).sendBookReturnReminder(any(), any(), any(), any());
        assertNotNull(delivery.getEmailSentAt());
        assertNotNull(delivery.getSmsSentAt());
    }

    @Test
    void returnedIssueIsSkippedEvenIfItChangedAfterTheDailySelection() {
        delivery.getIssueRecord().setReturnDate(LocalDate.of(2026, 12, 2));
        delivery.getIssueRecord().setStatus(IssueStatus.RETURNED);

        processor.sendEmail(8L);
        when(smsService.isEnabled()).thenReturn(true);
        processor.sendSms(8L);

        verify(mailSender, never()).send(any(SimpleMailMessage.class));
        verify(smsService, never()).sendBookReturnReminder(any(), any(), any(), any());
    }

    @Test
    void alreadySentChannelsAreNotSentAgain() {
        delivery.setEmailSentAt(LocalDateTime.now());
        delivery.setSmsSentAt(LocalDateTime.now());

        processor.sendEmail(8L);
        processor.sendSms(8L);

        verify(mailSender, never()).send(any(SimpleMailMessage.class));
        verify(smsService, never()).sendBookReturnReminder(any(), any(), any(), any());
        verify(reminderDeliveryRepository, never()).save(any(ReminderDelivery.class));
    }

    private static ReminderDelivery createDelivery() {
        User member = new User();
        member.setFullName("Riya Member");
        member.setEmail("member@example.test");
        member.setPhone("9876543210");

        Book book = new Book();
        book.setTitle("Distributed Systems");

        IssueRecord issueRecord = new IssueRecord();
        issueRecord.setId(18L);
        issueRecord.setUser(member);
        issueRecord.setBook(book);
        issueRecord.setDueDate(LocalDate.of(2026, 12, 2));
        issueRecord.setStatus(IssueStatus.ISSUED);

        ReminderDelivery reminderDelivery = new ReminderDelivery();
        reminderDelivery.setId(8L);
        reminderDelivery.setIssueRecord(issueRecord);
        reminderDelivery.setDueDate(issueRecord.getDueDate());
        return reminderDelivery;
    }
}
