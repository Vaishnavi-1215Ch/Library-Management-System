package com.college.library.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.college.library.entity.Fine;
import com.college.library.entity.IssueRecord;

public interface FineRepository extends JpaRepository<Fine, Long> {

    Optional<Fine> findByIssueRecord(IssueRecord issueRecord);

    List<Fine> findByPaidFalse();

    @Query("select fine from Fine fine where fine.issueRecord.user.id = :userId")
    List<Fine> findByIssueRecordUserId(@Param("userId") Long userId);

    @Query("select fine from Fine fine where fine.issueRecord.user.id = :userId and fine.paid = false")
    List<Fine> findByIssueRecordUserIdAndPaidFalse(@Param("userId") Long userId);
}
