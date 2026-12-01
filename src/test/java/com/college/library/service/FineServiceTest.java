package com.college.library.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import com.college.library.entity.Fine;
import com.college.library.entity.IssueRecord;
import com.college.library.repository.FineRepository;
import com.college.library.repository.IssueRecordRepository;

@ExtendWith(MockitoExtension.class)
class FineServiceTest {

    @Mock
    private FineRepository fineRepository;

    @Mock
    private IssueRecordRepository issueRecordRepository;

    @Test
    void calculationUpdatesExistingUnpaidFineThroughReturnDate() {
        FineService fineService = new FineService(
                fineRepository, issueRecordRepository, new BigDecimal("0.50"));
        IssueRecord issueRecord = new IssueRecord();
        issueRecord.setDueDate(LocalDate.now().minusDays(3));
        issueRecord.setReturnDate(LocalDate.now());
        Fine existingFine = new Fine();
        existingFine.setIssueRecord(issueRecord);
        existingFine.setAmount(new BigDecimal("1.00"));
        existingFine.setPaid(false);
        when(issueRecordRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(issueRecord));
        when(fineRepository.findByIssueRecord(issueRecord)).thenReturn(Optional.of(existingFine));
        when(fineRepository.save(any(Fine.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Fine calculated = fineService.calculateFine(9L).orElseThrow();

        assertEquals(new BigDecimal("1.50"), calculated.getAmount());
        verify(fineRepository).save(existingFine);
    }

    @Test
    void fineCannotBePaidWhileTheBookIsStillIssued() {
        FineService fineService = new FineService(
                fineRepository, issueRecordRepository, new BigDecimal("0.50"));
        Fine fine = new Fine();
        fine.setIssueRecord(new IssueRecord());
        when(fineRepository.findById(10L)).thenReturn(Optional.of(fine));

        assertThrows(IllegalStateException.class, () -> fineService.markFineAsPaid(10L));

        verify(fineRepository, never()).save(any(Fine.class));
    }

    @Test
    void unpaidFineListingCalculatesCurrentOverdueFine() {
        FineService fineService = new FineService(
                fineRepository, issueRecordRepository, new BigDecimal("0.50"));
        IssueRecord issueRecord = new IssueRecord();
        issueRecord.setId(11L);
        issueRecord.setDueDate(LocalDate.now().minusDays(2));
        issueRecord.setStatus(com.college.library.entity.IssueStatus.ISSUED);
        when(issueRecordRepository.findByDueDateBeforeAndStatus(
                any(LocalDate.class), eq(com.college.library.entity.IssueStatus.ISSUED)))
                .thenReturn(List.of(issueRecord));
        when(issueRecordRepository.findByStatus(com.college.library.entity.IssueStatus.OVERDUE))
                .thenReturn(List.of(issueRecord));
        when(issueRecordRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(issueRecord));
        when(issueRecordRepository.saveAll(anyList())).thenReturn(List.of(issueRecord));
        when(fineRepository.findByIssueRecord(issueRecord)).thenReturn(Optional.empty());
        when(fineRepository.save(any(Fine.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(fineRepository.findByPaidFalse()).thenReturn(List.of());

        fineService.findUnpaidFines();

        assertEquals(com.college.library.entity.IssueStatus.OVERDUE, issueRecord.getStatus());
        ArgumentCaptor<Fine> savedFine = ArgumentCaptor.forClass(Fine.class);
        verify(fineRepository).save(savedFine.capture());
        assertEquals(new BigDecimal("1.00"), savedFine.getValue().getAmount());
        assertFalse(savedFine.getValue().isPaid());
    }

    @Test
    void paidFineIsNotRecreatedOrRecalculated() {
        FineService fineService = new FineService(
                fineRepository, issueRecordRepository, new BigDecimal("0.50"));
        IssueRecord issueRecord = new IssueRecord();
        issueRecord.setDueDate(LocalDate.now().minusDays(3));
        issueRecord.setReturnDate(LocalDate.now());
        Fine paidFine = new Fine();
        paidFine.setIssueRecord(issueRecord);
        paidFine.setAmount(new BigDecimal("1.50"));
        paidFine.setPaid(true);
        when(issueRecordRepository.findByIdForUpdate(12L)).thenReturn(Optional.of(issueRecord));
        when(fineRepository.findByIssueRecord(issueRecord)).thenReturn(Optional.of(paidFine));

        Fine calculated = fineService.calculateFine(12L).orElseThrow();

        assertEquals(new BigDecimal("1.50"), calculated.getAmount());
        assertTrue(calculated.isPaid());
        verify(fineRepository, never()).save(any(Fine.class));
    }

    @Test
    void paidFineRemainsUnchangedWhenAllFinesAreRefreshed() {
        FineService fineService = new FineService(
                fineRepository, issueRecordRepository, new BigDecimal("0.50"));
        IssueRecord issueRecord = new IssueRecord();
        issueRecord.setId(19L);
        issueRecord.setDueDate(LocalDate.now().minusDays(3));
        issueRecord.setStatus(com.college.library.entity.IssueStatus.OVERDUE);
        Fine paidFine = new Fine();
        paidFine.setIssueRecord(issueRecord);
        paidFine.setAmount(new BigDecimal("1.50"));
        paidFine.setPaid(true);
        when(issueRecordRepository.findByDueDateBeforeAndStatus(
                any(LocalDate.class), eq(com.college.library.entity.IssueStatus.ISSUED)))
                .thenReturn(List.of());
        when(issueRecordRepository.findByStatus(com.college.library.entity.IssueStatus.OVERDUE))
                .thenReturn(List.of(issueRecord));
        when(issueRecordRepository.findByIdForUpdate(19L)).thenReturn(Optional.of(issueRecord));
        when(fineRepository.findByIssueRecord(issueRecord)).thenReturn(Optional.of(paidFine));
        when(fineRepository.findAll()).thenReturn(List.of(paidFine));

        List<Fine> fines = fineService.findAllFines();

        assertTrue(paidFine.isPaid());
        assertEquals(new BigDecimal("1.50"), paidFine.getAmount());
        assertEquals(List.of(paidFine), fines);
        verify(fineRepository).findByIssueRecord(issueRecord);
        verify(fineRepository, never()).save(any(Fine.class));
    }

    @Test
    void returnedFineCanBeMarkedPaid() {
        FineService fineService = new FineService(
                fineRepository, issueRecordRepository, new BigDecimal("0.50"));
        IssueRecord issueRecord = new IssueRecord();
        issueRecord.setReturnDate(LocalDate.now());
        Fine fine = new Fine();
        fine.setIssueRecord(issueRecord);
        fine.setAmount(new BigDecimal("2.00"));
        when(fineRepository.findById(13L)).thenReturn(Optional.of(fine));
        when(fineRepository.save(fine)).thenReturn(fine);

        Fine paid = fineService.markFineAsPaid(13L);

        assertTrue(paid.isPaid());
        verify(fineRepository).save(fine);
    }

    @Test
    void onTimeOrEarlyReturnHasZeroFine() {
        FineService fineService = new FineService(
                fineRepository, issueRecordRepository, new BigDecimal("0.50"));
        IssueRecord onTime = new IssueRecord();
        onTime.setDueDate(LocalDate.now());
        onTime.setReturnDate(LocalDate.now());
        IssueRecord early = new IssueRecord();
        early.setDueDate(LocalDate.now().plusDays(2));
        early.setReturnDate(LocalDate.now());

        when(issueRecordRepository.findByIdForUpdate(14L)).thenReturn(Optional.of(onTime));
        when(issueRecordRepository.findByIdForUpdate(15L)).thenReturn(Optional.of(early));

        assertTrue(fineService.calculateFine(14L).isEmpty());
        assertTrue(fineService.calculateFine(15L).isEmpty());

        verify(fineRepository, never()).findByIssueRecord(any(IssueRecord.class));
        verify(fineRepository, never()).save(any(Fine.class));
    }

    @Test
    void exactlyOneDayOverdueHasHalfRupeeFine() {
        FineService fineService = new FineService(
                fineRepository, issueRecordRepository, new BigDecimal("0.50"));
        IssueRecord issueRecord = new IssueRecord();
        issueRecord.setDueDate(LocalDate.now().minusDays(1));
        issueRecord.setReturnDate(LocalDate.now());
        when(issueRecordRepository.findByIdForUpdate(16L)).thenReturn(Optional.of(issueRecord));
        when(fineRepository.findByIssueRecord(issueRecord)).thenReturn(Optional.empty());
        when(fineRepository.save(any(Fine.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Fine calculated = fineService.calculateFine(16L).orElseThrow();

        assertEquals(new BigDecimal("0.50"), calculated.getAmount());
        assertFalse(calculated.isPaid());
        verify(fineRepository).save(calculated);
    }

    @Test
    void createsNewFineForOverdueBookNotReturned() {
        FineService fineService = new FineService(
                fineRepository, issueRecordRepository, new BigDecimal("0.50"));
        IssueRecord issueRecord = new IssueRecord();
        issueRecord.setDueDate(LocalDate.now().minusDays(3));
        issueRecord.setReturnDate(null);
        when(issueRecordRepository.findByIdForUpdate(17L)).thenReturn(Optional.of(issueRecord));
        when(fineRepository.findByIssueRecord(issueRecord)).thenReturn(Optional.empty());
        when(fineRepository.save(any(Fine.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Fine calculated = fineService.calculateFine(17L).orElseThrow();

        assertEquals(issueRecord, calculated.getIssueRecord());
        assertEquals(new BigDecimal("1.50"), calculated.getAmount());
        assertFalse(calculated.isPaid());
        verify(fineRepository).save(calculated);
    }

    @Test
    void returnedOverdueBookUsesActualReturnDate() {
        FineService fineService = new FineService(
                fineRepository, issueRecordRepository, new BigDecimal("0.50"));
        IssueRecord issueRecord = new IssueRecord();
        issueRecord.setDueDate(LocalDate.now().minusDays(10));
        issueRecord.setReturnDate(LocalDate.now().minusDays(7));
        when(issueRecordRepository.findByIdForUpdate(18L)).thenReturn(Optional.of(issueRecord));
        when(fineRepository.findByIssueRecord(issueRecord)).thenReturn(Optional.empty());
        when(fineRepository.save(any(Fine.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Fine calculated = fineService.calculateFine(18L).orElseThrow();

        assertEquals(new BigDecimal("1.50"), calculated.getAmount());
        verify(fineRepository).save(calculated);
    }
}
