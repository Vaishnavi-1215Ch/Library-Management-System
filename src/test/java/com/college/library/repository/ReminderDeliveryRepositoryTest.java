package com.college.library.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import com.college.library.entity.Book;
import com.college.library.entity.IssueRecord;
import com.college.library.entity.IssueStatus;
import com.college.library.entity.ReminderDelivery;
import com.college.library.entity.User;
import com.college.library.entity.UserRole;

@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:reminder-repository-test",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ReminderDeliveryRepositoryTest {

    @Autowired
    private IssueRecordRepository issueRecordRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void dueIssueSelectionIncludesTodayAndPastButExcludesFutureAndReturned() {
        LocalDate today = LocalDate.of(2026, 12, 2);
        User member = persistMember();
        Book book = persistBook();
        IssueRecord dueToday = persistIssue(member, book, today, IssueStatus.ISSUED, null);
        IssueRecord overdue = persistIssue(member, book, today.minusDays(4), IssueStatus.OVERDUE, null);
        persistIssue(member, book, today.plusDays(1), IssueStatus.ISSUED, null);
        persistIssue(member, book, today.minusDays(1), IssueStatus.RETURNED, today);
        persistIssue(member, book, today.minusDays(1), IssueStatus.ISSUED, today);
        entityManager.flush();

        List<IssueRecord> eligible = issueRecordRepository
                .findByDueDateLessThanEqualAndReturnDateIsNullAndStatusIn(
                        today, EnumSet.of(IssueStatus.ISSUED, IssueStatus.OVERDUE));

        assertEquals(2, eligible.size());
        assertEquals(
                Set.of(dueToday.getId(), overdue.getId()),
                eligible.stream().map(IssueRecord::getId).collect(java.util.stream.Collectors.toSet())
        );
    }

    @Test
    void reminderDeliveryUniqueConstraintPreventsDuplicateIssueAndDueDate() {
        User member = persistMember();
        Book book = persistBook();
        LocalDate dueDate = LocalDate.of(2026, 12, 2);
        IssueRecord issueRecord = persistIssue(member, book, dueDate, IssueStatus.ISSUED, null);
        entityManager.flush();
        entityManager.clear();

        ReminderDelivery first = createDelivery(issueRecord.getId(), dueDate);
        entityManager.persist(first);
        entityManager.flush();

        assertThrows(RuntimeException.class, () -> {
            entityManager.persist(createDelivery(issueRecord.getId(), dueDate));
            entityManager.flush();
        });
    }

    private User persistMember() {
        User member = new User();
        member.setFullName("Reminder Test Member");
        member.setEmail("reminder-test@example.test");
        member.setPassword("test-encoded-value");
        member.setRole(UserRole.MEMBER);
        member.setActive(true);
        member.setCreatedAt(LocalDateTime.now());
        entityManager.persist(member);
        return member;
    }

    private Book persistBook() {
        Book book = new Book();
        book.setTitle("Reminder Test Book");
        book.setAuthor("Test author");
        book.setIsbn("reminder-test-isbn");
        book.setTotalCopies(1);
        book.setAvailableCopies(0);
        entityManager.persist(book);
        return book;
    }

    private IssueRecord persistIssue(
            User member,
            Book book,
            LocalDate dueDate,
            IssueStatus status,
            LocalDate returnDate
    ) {
        IssueRecord issueRecord = new IssueRecord();
        issueRecord.setUser(member);
        issueRecord.setBook(book);
        issueRecord.setIssueDate(dueDate.minusDays(14));
        issueRecord.setDueDate(dueDate);
        issueRecord.setReturnDate(returnDate);
        issueRecord.setStatus(status);
        entityManager.persist(issueRecord);
        return issueRecord;
    }

    private ReminderDelivery createDelivery(Long issueRecordId, LocalDate dueDate) {
        ReminderDelivery delivery = new ReminderDelivery();
        delivery.setIssueRecord(entityManager.getEntityManager().getReference(IssueRecord.class, issueRecordId));
        delivery.setDueDate(dueDate);
        delivery.setCreatedAt(LocalDateTime.now());
        return delivery;
    }
}
