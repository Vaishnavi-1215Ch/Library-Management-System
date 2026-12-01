package com.college.library.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import com.college.library.entity.Book;
import com.college.library.entity.Fine;
import com.college.library.entity.IssueRecord;
import com.college.library.entity.IssueStatus;
import com.college.library.entity.User;
import com.college.library.entity.UserRole;

@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fine-repository-test",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class FineRepositoryTest {

    @Autowired
    private FineRepository fineRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void findByPaidFalseReturnsOnlyUnpaidFines() {
        User member = persistMember("unpaid-query@example.test");
        Book book = persistBook("Unpaid query book", "fine-repository-1");
        Fine unpaidFine = persistFine(member, book, false);
        persistFine(member, book, true);
        entityManager.flush();

        List<Fine> unpaidFines = fineRepository.findByPaidFalse();

        assertEquals(1, unpaidFines.size());
        assertEquals(unpaidFine.getId(), unpaidFines.get(0).getId());
        assertFalse(unpaidFines.get(0).isPaid());
    }

    @Test
    void findByIssueRecordUserIdAndPaidFalseReturnsOnlyThatMembersUnpaidFines() {
        User memberA = persistMember("member-a@example.test");
        User memberB = persistMember("member-b@example.test");
        Book book = persistBook("Member query book", "fine-repository-2");
        Fine memberAUnpaidFine = persistFine(memberA, book, false);
        persistFine(memberA, book, true);
        persistFine(memberB, book, false);
        entityManager.flush();

        List<Fine> unpaidFines = fineRepository.findByIssueRecordUserIdAndPaidFalse(memberA.getId());

        assertEquals(1, unpaidFines.size());
        assertEquals(memberAUnpaidFine.getId(), unpaidFines.get(0).getId());
        assertFalse(unpaidFines.get(0).isPaid());
    }

    private User persistMember(String email) {
        User member = new User();
        member.setFullName("Test member");
        member.setEmail(email);
        member.setPassword("test-encoded-value");
        member.setRole(UserRole.MEMBER);
        member.setActive(true);
        member.setCreatedAt(LocalDateTime.now());
        entityManager.persist(member);
        return member;
    }

    private Book persistBook(String title, String isbn) {
        Book book = new Book();
        book.setTitle(title);
        book.setAuthor("Test author");
        book.setIsbn(isbn);
        book.setTotalCopies(1);
        book.setAvailableCopies(0);
        entityManager.persist(book);
        return book;
    }

    private Fine persistFine(User member, Book book, boolean paid) {
        IssueRecord issueRecord = new IssueRecord();
        issueRecord.setUser(member);
        issueRecord.setBook(book);
        issueRecord.setIssueDate(LocalDate.now().minusDays(7));
        issueRecord.setDueDate(LocalDate.now().plusDays(7));
        issueRecord.setStatus(IssueStatus.RETURNED);
        entityManager.persist(issueRecord);

        Fine fine = new Fine();
        fine.setIssueRecord(issueRecord);
        fine.setAmount(new BigDecimal("1.00"));
        fine.setPaid(paid);
        fine.setCreatedAt(LocalDateTime.now());
        entityManager.persist(fine);
        return fine;
    }
}
