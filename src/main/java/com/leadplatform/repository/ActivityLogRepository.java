package com.leadplatform.repository;

import com.leadplatform.model.ActivityLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long> {
    List<ActivityLog> findByLeadIdOrderByCreatedAtDesc(Long leadId);
}
