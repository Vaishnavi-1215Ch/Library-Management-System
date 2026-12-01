package com.college.library.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import com.college.library.entity.Book;
import com.college.library.entity.Fine;
import com.college.library.entity.IssueRecord;
import com.college.library.entity.IssueStatus;
import com.college.library.entity.User;
import com.college.library.entity.UserRole;
import com.college.library.repository.BookRepository;
import com.college.library.repository.FineRepository;
import com.college.library.repository.IssueRecordRepository;
import com.college.library.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class IssueRecordServiceTest {

    @Mock
    private IssueRecordRepository issueRecordRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private BookRepository bookRepository;

    @Mock
    private FineRepository fineRepository;

    @Mock
    private FineService fineService;

    @InjectMocks
    private IssueRecordService issueRecordService;

    @Test
    void issueBookSetsLoanDatesAndDecrementsAvailability() {
        User member = new User();
        member.setRole(UserRole.MEMBER);
        member.setActive(true);
        Book book = new Book();
        book.setId(11L);
        book.setTotalCopies(3);
        book.setAvailableCopies(2);
        when(userRepository.findById(4L)).thenReturn(Optional.of(member));
        when(bookRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(book));
        when(issueRecordRepository.existsByUserAndBookAndStatusIn(
                any(User.class), any(Book.class), anyCollection())).thenReturn(false);
        when(bookRepository.save(book)).thenReturn(book);
        when(issueRecordRepository.save(any(IssueRecord.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        IssueRecord issued = issueRecordService.issueBook(4L, 11L);

        assertEquals(LocalDate.now(), issued.getIssueDate());
        assertEquals(LocalDate.now().plusDays(14), issued.getDueDate());
        assertEquals(IssueStatus.ISSUED, issued.getStatus());
        assertEquals(1, book.getAvailableCopies());
    }

    @Test
    void renewalIsRejectedOnOrAfterDueDate() {
        IssueRecord issueRecord = new IssueRecord();
        issueRecord.setStatus(IssueStatus.ISSUED);
        issueRecord.setDueDate(LocalDate.now());
        when(issueRecordRepository.findByIdForUpdate(15L)).thenReturn(Optional.of(issueRecord));

        assertThrows(IllegalStateException.class, () -> issueRecordService.renewIssue(15L));

        verify(issueRecordRepository, never()).save(any(IssueRecord.class));
    }

    @Test
    void findingMemberOverdueRecordsRefreshesOverdueStatuses() {
        User member = new User();
        IssueRecord overdue = new IssueRecord();
        overdue.setStatus(IssueStatus.ISSUED);
        when(issueRecordRepository.findByDueDateBeforeAndStatus(
                any(LocalDate.class), eq(IssueStatus.ISSUED))).thenReturn(List.of(overdue));
        when(issueRecordRepository.findByStatus(IssueStatus.OVERDUE)).thenReturn(List.of(overdue));
        when(userRepository.findById(4L)).thenReturn(Optional.of(member));
        when(issueRecordRepository.findByUser(member)).thenReturn(List.of(overdue));
        when(issueRecordRepository.saveAll(anyList())).thenReturn(List.of(overdue));

        var records = issueRecordService.findOverdueRecordsByUser(4L);

        assertEquals(1, records.size());
        assertEquals(IssueStatus.OVERDUE, overdue.getStatus());
        verify(issueRecordRepository).saveAll(anyList());
    }

    @Test
    void issuingBookWithNoAvailableCopiesDoesNotCreateIssue() {
        User member = new User();
        member.setRole(UserRole.MEMBER);
        member.setActive(true);
        Book book = new Book();
        book.setId(11L);
        book.setTotalCopies(1);
        book.setAvailableCopies(0);
        when(userRepository.findById(4L)).thenReturn(Optional.of(member));
        when(bookRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(book));
        when(issueRecordRepository.existsByUserAndBookAndStatusIn(
                any(User.class), any(Book.class), anyCollection())).thenReturn(false);

        assertThrows(IllegalStateException.class, () -> issueRecordService.issueBook(4L, 11L));

        verify(issueRecordRepository, never()).save(any(IssueRecord.class));
        verify(bookRepository, never()).save(any(Book.class));
    }

    @Test
    void duplicateActiveIssueIsRejected() {
        User member = new User();
        member.setRole(UserRole.MEMBER);
        member.setActive(true);
        Book book = new Book();
        book.setId(11L);
        book.setTotalCopies(1);
        book.setAvailableCopies(1);
        when(userRepository.findById(4L)).thenReturn(Optional.of(member));
        when(bookRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(book));
        when(issueRecordRepository.existsByUserAndBookAndStatusIn(
                any(User.class), any(Book.class), anyCollection())).thenReturn(true);

        assertThrows(IllegalStateException.class, () -> issueRecordService.issueBook(4L, 11L));

        verify(issueRecordRepository, never()).save(any(IssueRecord.class));
        verify(bookRepository, never()).save(any(Book.class));
    }

    @Test
    void renewalAddsFourteenDaysToExistingDueDateAndHasNoRenewalLimit() {
        IssueRecord issueRecord = new IssueRecord();
        LocalDate initialDueDate = LocalDate.now().plusDays(5);
        issueRecord.setDueDate(initialDueDate);
        issueRecord.setStatus(IssueStatus.ISSUED);
        when(issueRecordRepository.findByIdForUpdate(15L)).thenReturn(Optional.of(issueRecord));
        when(issueRecordRepository.save(issueRecord)).thenReturn(issueRecord);

        issueRecordService.renewIssue(15L);
        issueRecordService.renewIssue(15L);

        assertEquals(initialDueDate.plusDays(28), issueRecord.getDueDate());
    }

    @Test
    void returningBookRestoresAvailabilityAndCalculatesFinalFine() {
        Book book = new Book();
        book.setId(11L);
        book.setTotalCopies(3);
        book.setAvailableCopies(2);
        IssueRecord issueRecord = new IssueRecord();
        issueRecord.setId(15L);
        issueRecord.setBook(book);
        issueRecord.setDueDate(LocalDate.now().minusDays(1));
        issueRecord.setStatus(IssueStatus.OVERDUE);
        when(issueRecordRepository.findByIdForUpdate(15L)).thenReturn(Optional.of(issueRecord));
        when(bookRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(book));
        when(bookRepository.save(book)).thenReturn(book);
        when(issueRecordRepository.save(issueRecord)).thenReturn(issueRecord);

        IssueRecord returned = issueRecordService.returnBook(15L);

        assertEquals(IssueStatus.RETURNED, returned.getStatus());
        assertEquals(LocalDate.now(), returned.getReturnDate());
        assertEquals(3, book.getAvailableCopies());
        verify(fineService).calculateFine(15L);
    }

    @Test
    void completeOverdueReturnCreatesCorrectUnpaidFine() {
        Book book = new Book();
        book.setId(12L);
        book.setTotalCopies(3);
        book.setAvailableCopies(2);

        IssueRecord issueRecord = new IssueRecord();
        issueRecord.setId(16L);
        issueRecord.setBook(book);
        issueRecord.setDueDate(LocalDate.now().minusDays(3));
        issueRecord.setStatus(IssueStatus.OVERDUE);

        FineService realFineService =
                new FineService(fineRepository, issueRecordRepository, new BigDecimal("0.50"));
        IssueRecordService completeWorkflowService = new IssueRecordService(
                issueRecordRepository, userRepository, bookRepository, realFineService);

        when(issueRecordRepository.findByIdForUpdate(16L)).thenReturn(Optional.of(issueRecord));
        when(bookRepository.findByIdForUpdate(12L)).thenReturn(Optional.of(book));
        when(bookRepository.save(book)).thenReturn(book);
        when(issueRecordRepository.save(issueRecord)).thenReturn(issueRecord);
        when(fineRepository.findByIssueRecord(issueRecord)).thenReturn(Optional.empty());
        when(fineRepository.save(any(Fine.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        IssueRecord returned = completeWorkflowService.returnBook(16L);

        assertEquals(IssueStatus.RETURNED, returned.getStatus());
        assertEquals(LocalDate.now(), returned.getReturnDate());
        assertEquals(3, book.getAvailableCopies());

        ArgumentCaptor<Fine> fineCaptor = ArgumentCaptor.forClass(Fine.class);
        verify(fineRepository).save(fineCaptor.capture());
        Fine savedFine = fineCaptor.getValue();
        assertEquals(new BigDecimal("1.50"), savedFine.getAmount());
        assertEquals(issueRecord, savedFine.getIssueRecord());
        assertFalse(savedFine.isPaid());
    }
}
