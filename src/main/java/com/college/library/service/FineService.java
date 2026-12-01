package com.college.library.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.college.library.entity.Fine;
import com.college.library.entity.IssueRecord;
import com.college.library.entity.IssueStatus;
import com.college.library.repository.FineRepository;
import com.college.library.repository.IssueRecordRepository;

import jakarta.persistence.EntityNotFoundException;

@Service
public class FineService {

    private final FineRepository fineRepository;
    private final IssueRecordRepository issueRecordRepository;
    private final BigDecimal dailyFineRate;

    public FineService(
            FineRepository fineRepository,
            IssueRecordRepository issueRecordRepository,
            @Value("${library.fine.daily-rate}") BigDecimal dailyFineRate
    ) {
        if (dailyFineRate == null || dailyFineRate.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("The daily fine rate must be zero or greater.");
        }
        this.fineRepository = fineRepository;
        this.issueRecordRepository = issueRecordRepository;
        this.dailyFineRate = dailyFineRate;
    }

    @Transactional
    public Optional<Fine> calculateFine(Long issueRecordId) {
        IssueRecord issueRecord = issueRecordRepository.findByIdForUpdate(issueRecordId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Issue record not found with id " + issueRecordId + "."));
        LocalDate dueDate = issueRecord.getDueDate();
        if (dueDate == null) {
            throw new IllegalStateException("The issue record has no due date.");
        }

        LocalDate accrualEndDate = issueRecord.getReturnDate() == null
                ? LocalDate.now()
                : issueRecord.getReturnDate();
        long overdueDays = ChronoUnit.DAYS.between(dueDate, accrualEndDate);
        if (overdueDays <= 0) {
            return Optional.empty();
        }

        BigDecimal amount = dailyFineRate
                .multiply(BigDecimal.valueOf(overdueDays))
                .setScale(2, RoundingMode.HALF_UP);

        Optional<Fine> existingFine = fineRepository.findByIssueRecord(issueRecord);
        if (existingFine.isPresent()) {
            Fine fine = existingFine.get();
            if (!fine.isPaid()) {
                fine.setAmount(amount);
                fineRepository.save(fine);
            }
            return Optional.of(fine);
        }

        Fine fine = new Fine();
        fine.setIssueRecord(issueRecord);
        fine.setAmount(amount);
        fine.setPaid(false);
        fine.setCreatedAt(LocalDateTime.now());
        return Optional.of(fineRepository.save(fine));
    }

    @Transactional
    public List<Fine> findUnpaidFines() {
        refreshOverdueFines();
        return fineRepository.findByPaidFalse();
    }

    @Transactional
    public List<Fine> findAllFines() {
        refreshOverdueFines();
        return fineRepository.findAll();
    }

    @Transactional
    public List<Fine> findFinesByUser(Long userId) {
        refreshOverdueFines();
        return fineRepository.findByIssueRecordUserId(userId);
    }

    @Transactional
    public List<Fine> findUnpaidFinesByUser(Long userId) {
        refreshOverdueFines();
        return fineRepository.findByIssueRecordUserIdAndPaidFalse(userId);
    }

    @Transactional
    public Fine markFineAsPaid(Long fineId) {
        Fine fine = fineRepository.findById(fineId)
                .orElseThrow(() -> new EntityNotFoundException("Fine not found with id " + fineId + "."));
        if (fine.getIssueRecord().getReturnDate() == null) {
            throw new IllegalStateException("A fine can only be paid after the book has been returned.");
        }
        fine.setPaid(true);
        return fineRepository.save(fine);
    }

    private void refreshOverdueFines() {
        List<IssueRecord> newlyOverdue =
                issueRecordRepository.findByDueDateBeforeAndStatus(LocalDate.now(), IssueStatus.ISSUED);
        newlyOverdue.forEach(issueRecord -> issueRecord.setStatus(IssueStatus.OVERDUE));
        issueRecordRepository.saveAll(newlyOverdue);
        issueRecordRepository.findByStatus(IssueStatus.OVERDUE)
                .forEach(issueRecord -> calculateFine(issueRecord.getId()));
    }
}
