package com.employee.transport.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Resolves the Redis template used for security revocation state.
 * When app.security.revocation.redis.host is set (e.g. a dedicated noeviction AOF
 * Redis instance in production), revocation writes go strictly to that isolated store
 * rather than the evictable application cache Redis.
 */
@Component
public class RevocationRedisClient implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(RevocationRedisClient.class);

    private final ObjectProvider<StringRedisTemplate> fallbackProvider;
    private final LettuceConnectionFactory dedicatedFactory;
    private final StringRedisTemplate dedicatedTemplate;
    private final boolean fallbackEnabled;

    @Autowired
    public RevocationRedisClient(
            ObjectProvider<StringRedisTemplate> fallbackProvider,
            @Value("${app.security.revocation.redis.host:}") String host,
            @Value("${app.security.revocation.redis.port:6379}") int port,
            @Value("${app.security.revocation.redis.password:}") String password,
            @Value("${spring.cache.type:redis}") String cacheType) {
        this.fallbackProvider = fallbackProvider;
        this.fallbackEnabled = cacheType == null || !"none".equalsIgnoreCase(cacheType.trim());
        if (host != null && !host.isBlank()) {
            RedisStandaloneConfiguration config = new RedisStandaloneConfiguration(host.trim(), port);
            if (password != null && !password.isBlank()) {
                config.setPassword(RedisPassword.of(password));
            }
            LettuceClientConfiguration clientConfig = LettuceClientConfiguration.builder()
                    .commandTimeout(Duration.ofSeconds(2))
                    .build();
            LettuceConnectionFactory factory = new LettuceConnectionFactory(config, clientConfig);
            factory.afterPropertiesSet();
            StringRedisTemplate template = new StringRedisTemplate();
            template.setConnectionFactory(factory);
            template.afterPropertiesSet();
            this.dedicatedFactory = factory;
            this.dedicatedTemplate = template;
            log.info("Configured dedicated non-evicting revocation Redis client at {}:{}", host.trim(), port);
        } else {
            this.dedicatedFactory = null;
            this.dedicatedTemplate = null;
        }
    }

    public RevocationRedisClient(ObjectProvider<StringRedisTemplate> fallbackProvider) {
        this.fallbackProvider = fallbackProvider;
        this.dedicatedFactory = null;
        this.dedicatedTemplate = null;
        this.fallbackEnabled = true;
    }

    public StringRedisTemplate getTemplate() {
        if (dedicatedTemplate != null) {
            return dedicatedTemplate;
        }
        if (!fallbackEnabled) {
            return null;
        }
        return fallbackProvider != null ? fallbackProvider.getIfAvailable() : null;
    }

    public boolean isDedicated() {
        return dedicatedTemplate != null;
    }

    @Override
    public void destroy() {
        if (dedicatedFactory != null) {
            dedicatedFactory.destroy();
        }
    }
}
