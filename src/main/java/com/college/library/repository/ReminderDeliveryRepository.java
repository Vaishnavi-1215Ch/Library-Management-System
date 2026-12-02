package com.college.library.repository;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.college.library.entity.ReminderDelivery;

import jakarta.persistence.LockModeType;

public interface ReminderDeliveryRepository extends JpaRepository<ReminderDelivery, Long> {

    Optional<ReminderDelivery> findByIssueRecordIdAndDueDate(Long issueRecordId, LocalDate dueDate);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = {"issueRecord", "issueRecord.user", "issueRecord.book"})
    @Query("select delivery from ReminderDelivery delivery where delivery.id = :id")
    Optional<ReminderDelivery> findByIdForUpdate(@Param("id") Long id);
}
