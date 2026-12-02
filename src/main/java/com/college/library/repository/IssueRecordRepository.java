package com.college.library.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.college.library.entity.Book;
import com.college.library.entity.IssueRecord;
import com.college.library.entity.IssueStatus;
import com.college.library.entity.User;

import jakarta.persistence.LockModeType;

public interface IssueRecordRepository extends JpaRepository<IssueRecord, Long> {

    List<IssueRecord> findByUser(User user);

    List<IssueRecord> findByBook(Book book);

    List<IssueRecord> findByStatus(IssueStatus status);

    List<IssueRecord> findByDueDateBeforeAndStatus(LocalDate dueDate, IssueStatus status);

    @EntityGraph(attributePaths = {"user", "book"})
    List<IssueRecord> findByDueDateLessThanEqualAndReturnDateIsNullAndStatusIn(
            LocalDate dueDate, Collection<IssueStatus> statuses);

    boolean existsByUserAndBookAndStatusIn(User user, Book book, Collection<IssueStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select issueRecord from IssueRecord issueRecord where issueRecord.id = :id")
    Optional<IssueRecord> findByIdForUpdate(@Param("id") Long id);
}
