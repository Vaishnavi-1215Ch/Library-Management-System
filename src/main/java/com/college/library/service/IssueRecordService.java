package com.college.library.service;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.college.library.entity.Book;
import com.college.library.entity.IssueRecord;
import com.college.library.entity.IssueStatus;
import com.college.library.entity.User;
import com.college.library.entity.UserRole;
import com.college.library.repository.BookRepository;
import com.college.library.repository.IssueRecordRepository;
import com.college.library.repository.UserRepository;

import jakarta.persistence.EntityNotFoundException;

@Service
public class IssueRecordService {

    private static final int LOAN_PERIOD_DAYS = 14;
    private static final EnumSet<IssueStatus> ACTIVE_STATUSES =
            EnumSet.of(IssueStatus.ISSUED, IssueStatus.OVERDUE);

    private final IssueRecordRepository issueRecordRepository;
    private final UserRepository userRepository;
    private final BookRepository bookRepository;
    private final FineService fineService;

    public IssueRecordService(
            IssueRecordRepository issueRecordRepository,
            UserRepository userRepository,
            BookRepository bookRepository,
            FineService fineService
    ) {
        this.issueRecordRepository = issueRecordRepository;
        this.userRepository = userRepository;
        this.bookRepository = bookRepository;
        this.fineService = fineService;
    }

    @Transactional
    public IssueRecord issueBook(Long userId, Long bookId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found with id " + userId + "."));
        if (!user.isActive()) {
            throw new IllegalStateException("Inactive users cannot borrow books.");
        }
        if (user.getRole() != UserRole.MEMBER) {
            throw new IllegalArgumentException("Only members can borrow books.");
        }

        Book book = getBookForUpdate(bookId);
        validateBookInventory(book);
        if (issueRecordRepository.existsByUserAndBookAndStatusIn(user, book, ACTIVE_STATUSES)) {
            throw new IllegalStateException("The member already has an active issue for this book.");
        }
        if (book.getAvailableCopies() <= 0) {
            throw new IllegalStateException("No copies of this book are available.");
        }

        LocalDate issueDate = LocalDate.now();
        IssueRecord issueRecord = new IssueRecord();
        issueRecord.setUser(user);
        issueRecord.setBook(book);
        issueRecord.setIssueDate(issueDate);
        issueRecord.setDueDate(issueDate.plusDays(LOAN_PERIOD_DAYS));
        issueRecord.setStatus(IssueStatus.ISSUED);
        book.setAvailableCopies(book.getAvailableCopies() - 1);
        bookRepository.save(book);
        return issueRecordRepository.save(issueRecord);
    }

    @Transactional
    public IssueRecord returnBook(Long issueRecordId) {
        IssueRecord issueRecord = getIssueRecordForUpdate(issueRecordId);
        if (issueRecord.getStatus() != IssueStatus.ISSUED
                && issueRecord.getStatus() != IssueStatus.OVERDUE) {
            throw new IllegalStateException("Only issued or overdue books can be returned.");
        }
        if (issueRecord.getReturnDate() != null) {
            throw new IllegalStateException("This issue record has already been returned.");
        }

        Book book = getBookForUpdate(issueRecord.getBook().getId());
        validateBookInventory(book);
        if (book.getAvailableCopies() == book.getTotalCopies()) {
            throw new IllegalStateException("Returning this book would exceed its total copy count.");
        }

        issueRecord.setReturnDate(LocalDate.now());
        issueRecord.setStatus(IssueStatus.RETURNED);
        book.setAvailableCopies(book.getAvailableCopies() + 1);
        bookRepository.save(book);
        IssueRecord savedIssueRecord = issueRecordRepository.save(issueRecord);
        fineService.calculateFine(savedIssueRecord.getId());
        return savedIssueRecord;
    }

    @Transactional
    public IssueRecord renewIssue(Long issueRecordId) {
        IssueRecord issueRecord = getIssueRecordForUpdate(issueRecordId);
        if (issueRecord.getStatus() != IssueStatus.ISSUED || issueRecord.getReturnDate() != null) {
            throw new IllegalStateException("Only an active, non-overdue issue can be renewed.");
        }
        if (!LocalDate.now().isBefore(issueRecord.getDueDate())) {
            throw new IllegalStateException("A book can only be renewed before its current due date.");
        }

        issueRecord.setDueDate(issueRecord.getDueDate().plusDays(LOAN_PERIOD_DAYS));
        return issueRecordRepository.save(issueRecord);
    }

    @Transactional
    public List<IssueRecord> markOverdueRecords() {
        List<IssueRecord> newlyOverdue =
                issueRecordRepository.findByDueDateBeforeAndStatus(LocalDate.now(), IssueStatus.ISSUED);
        newlyOverdue.forEach(issueRecord -> issueRecord.setStatus(IssueStatus.OVERDUE));
        issueRecordRepository.saveAll(newlyOverdue);
        return issueRecordRepository.findByStatus(IssueStatus.OVERDUE);
    }

    @Transactional(readOnly = true)
    public List<IssueRecord> listIssueRecords() {
        return issueRecordRepository.findAll();
    }

    @Transactional
    public List<IssueRecord> findOverdueRecords() {
        return markOverdueRecords();
    }

    @Transactional
    public List<IssueRecord> findOverdueRecordsByUser(Long userId) {
        markOverdueRecords();
        return findRecordsByUser(userId).stream()
                .filter(issueRecord -> issueRecord.getStatus() == IssueStatus.OVERDUE)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<IssueRecord> findRecordsByUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found with id " + userId + "."));
        return issueRecordRepository.findByUser(user);
    }

    @Transactional(readOnly = true)
    public List<IssueRecord> findRecordsByBook(Long bookId) {
        Book book = bookRepository.findById(bookId)
                .orElseThrow(() -> new EntityNotFoundException("Book not found with id " + bookId + "."));
        return issueRecordRepository.findByBook(book);
    }

    private IssueRecord getIssueRecordForUpdate(Long id) {
        return issueRecordRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new EntityNotFoundException("Issue record not found with id " + id + "."));
    }

    private Book getBookForUpdate(Long id) {
        return bookRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new EntityNotFoundException("Book not found with id " + id + "."));
    }

    private static void validateBookInventory(Book book) {
        if (book.getTotalCopies() < 0
                || book.getAvailableCopies() < 0
                || book.getAvailableCopies() > book.getTotalCopies()) {
            throw new IllegalStateException("The book's stored copy counts are inconsistent.");
        }
    }
}
