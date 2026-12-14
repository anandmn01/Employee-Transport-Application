package com.employee.transport.repository;

import com.employee.transport.entity.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    @Query(
        value = """
            WITH due AS (
                SELECT id FROM public.outbox_events
                WHERE service_name = :serviceName
                  AND (
                      (status IN ('PENDING', 'FAILED') AND next_attempt_at <= CURRENT_TIMESTAMP)
                      OR (status = 'PROCESSING' AND claimed_until IS NOT NULL AND claimed_until <= CURRENT_TIMESTAMP)
                  )
                ORDER BY created_at ASC
                LIMIT :batchSize
                FOR UPDATE SKIP LOCKED
            )
            UPDATE public.outbox_events o
            SET status = 'PROCESSING',
                claimed_by = :workerId,
                claimed_until = :leaseUntil
            FROM due
            WHERE o.id = due.id
            RETURNING o.*
        """,
        nativeQuery = true
    )
    List<OutboxEvent> claimDueEvents(
            @Param("serviceName") String serviceName,
            @Param("workerId") String workerId,
            @Param("leaseUntil") OffsetDateTime leaseUntil,
            @Param("batchSize") int batchSize
    );

    @Modifying
    @Query("""
        UPDATE OutboxEvent o
        SET o.status = 'PUBLISHED',
            o.publishedAt = :publishedAt,
            o.lastError = null,
            o.claimedBy = null,
            o.claimedUntil = null
        WHERE o.id = :id
          AND o.claimedBy = :workerId
    """)
    int markPublishedIfOwned(
            @Param("id") Long id,
            @Param("workerId") String workerId,
            @Param("publishedAt") OffsetDateTime publishedAt
    );

    @Modifying
    @Query("""
        UPDATE OutboxEvent o
        SET o.status = :status,
            o.retryCount = :retryCount,
            o.nextAttemptAt = :nextAttemptAt,
            o.lastError = :lastError,
            o.claimedBy = null,
            o.claimedUntil = null
        WHERE o.id = :id
          AND o.claimedBy = :workerId
    """)
    int markFailedIfOwned(
            @Param("id") Long id,
            @Param("workerId") String workerId,
            @Param("status") String status,
            @Param("retryCount") int retryCount,
            @Param("nextAttemptAt") OffsetDateTime nextAttemptAt,
            @Param("lastError") String lastError
    );

    @Modifying
    @Query("""
        UPDATE OutboxEvent o
        SET o.claimedUntil = :leaseUntil
        WHERE o.id IN :ids
          AND o.claimedBy = :workerId
          AND o.status = 'PROCESSING'
    """)
    int renewLeaseIfOwned(
            @Param("ids") List<Long> ids,
            @Param("workerId") String workerId,
            @Param("leaseUntil") OffsetDateTime leaseUntil
    );

    List<OutboxEvent> findTop50ByOrderByCreatedAtDesc();
}
