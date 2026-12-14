package com.employee.transport.health;

import com.employee.transport.service.RevocationRedisClient;
import com.employee.transport.service.TokenRevocationService;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

@Component("revocationReadiness")
public class RevocationReadinessHealthIndicator implements HealthIndicator {

    private final TokenRevocationService tokenRevocationService;
    private final RevocationRedisClient revocationRedisClient;

    public RevocationReadinessHealthIndicator(
            TokenRevocationService tokenRevocationService,
            RevocationRedisClient revocationRedisClient) {
        this.tokenRevocationService = tokenRevocationService;
        this.revocationRedisClient = revocationRedisClient;
    }

    @Override
    public Health health() {
        if (tokenRevocationService.isPostgresStoreFailed()) {
            return Health.down()
                    .withDetail("postgresRevocationStore", "unavailable")
                    .build();
        }
        if (revocationRedisClient.getTemplate() == null) {
            return Health.up()
                    .withDetail("redisRevocationCache", "not-configured")
                    .withDetail("postgresRevocationStore", "verified")
                    .build();
        }
        if (tokenRevocationService.isRedisSecurityStateTrustworthy()) {
            return Health.up()
                    .withDetail("redisRevocationCache", "synchronized")
                    .build();
        }
        return Health.down()
                .withDetail("redisRevocationCache", "untrusted")
                .withDetail("sentinelInvalidationPending", tokenRevocationService.isSentinelInvalidationPending())
                .build();
    }
}
