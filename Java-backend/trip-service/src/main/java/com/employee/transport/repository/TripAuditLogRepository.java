package com.employee.transport.repository;

import com.employee.transport.entity.TripAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TripAuditLogRepository extends JpaRepository<TripAuditLog, Long> {

    List<TripAuditLog> findTop50ByOrderByCreatedAtDesc();
}
