package com.employee.transport.messaging;

import com.employee.transport.entity.OutboxEvent;
import com.employee.transport.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Isolated short-transaction boundary helper for the Transactional Outbox relay:
 * 1) claimBatch opens a brief REQUIRES_NEW TX, stamps PROCESSING + lease, and commits immediately.
 * 2) Kafka network I/O runs completely outside any database transaction or lock.
 * 3) markPublished / markFailed update state in brief fenced REQUIRES_NEW transactions.
 */
@Service
@RequiredArgsConstructor
public class OutboxTransactionStore {

    private final OutboxEventRepository outboxEventRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<OutboxEvent> claimBatch(
            String serviceName,
            String workerId,
            Duration leaseDuration,
            int batchSize) {
        OffsetDateTime leaseUntil = OffsetDateTime.now().plus(leaseDuration);
        return outboxEventRepository.claimDueEvents(serviceName, workerId, leaseUntil, batchSize);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int renewBatchLease(List<Long> ids, String workerId, Duration leaseDuration) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        return outboxEventRepository.renewLeaseIfOwned(
                ids, workerId, OffsetDateTime.now().plus(leaseDuration));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markPublished(Long id, String workerId) {
        return outboxEventRepository.markPublishedIfOwned(id, workerId, OffsetDateTime.now()) > 0;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markFailed(
            Long id,
            String workerId,
            int currentRetryCount,
            int maxRetries,
            String errorMessage) {
        int attempts = currentRetryCount + 1;
        String nextStatus = attempts >= maxRetries ? "DEAD" : "FAILED";
        long backoffSec = Math.min(60L, (1L << attempts));
        OffsetDateTime nextAttempt = OffsetDateTime.now().plusSeconds(backoffSec);
        return outboxEventRepository.markFailedIfOwned(
                id, workerId, nextStatus, attempts, nextAttempt, truncate(errorMessage, 490)) > 0;
    }

    private static String truncate(String msg, int maxLen) {
        if (msg == null) {
            return "Unknown publish failure";
        }
        return msg.length() <= maxLen ? msg : msg.substring(0, maxLen);
    }
}
