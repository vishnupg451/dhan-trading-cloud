package vpg.cloudtrading.dhan.config;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;

/**
 * Resilience configuration for Dhan API calls.
 * 
 * Uses Resilience4j RateLimiter with evenly-spaced permits to prevent bursts.
 * Instead of granting N permits at the start of each second (which causes burst),
 * we grant 1 permit every (1000/N) ms. This spreads requests evenly across the window.
 * 
 * Example: 10 req/sec = 1 permit every 100ms. Even if 50 requests arrive at once,
 * they queue up and fire one every 100ms — no burst, no 429s from Dhan.
 * 
 * Rate limits (per Dhan API docs, effective 21st March 2026):
 * - Order APIs: 10 requests/second (reduced from 25; market orders converted to limit with MPP)
 * - Non-trading APIs: 10 requests/second
 */
@Configuration
public class ResilienceConfig {

    @Value("${dhan.api.rate-limit.order-limit-per-second:10}")
    private int orderLimitPerSecond;

    @Value("${dhan.api.rate-limit.data-limit-per-second:10}")
    private int dataLimitPerSecond;

    @Value("${dhan.api.rate-limit.timeout-ms:5000}")
    private int rateLimitTimeoutMs;

    // ========== Rate Limiters (evenly-spaced permits) ==========

    @Bean
    public RateLimiter dhanOrderRateLimiter() {
        // 1 permit per (1000/orderLimitPerSecond) ms = evenly spaced
        RateLimiterConfig config = RateLimiterConfig.custom()
            .limitForPeriod(1)
            .limitRefreshPeriod(Duration.ofMillis(1000 / orderLimitPerSecond))
            .timeoutDuration(Duration.ofMillis(rateLimitTimeoutMs))
            .build();
        return RateLimiterRegistry.of(config).rateLimiter("dhanOrderRateLimiter");
    }

    @Bean
    public RateLimiter dhanDataRateLimiter() {
        // 1 permit per (1000/dataLimitPerSecond) ms = evenly spaced
        RateLimiterConfig config = RateLimiterConfig.custom()
            .limitForPeriod(1)
            .limitRefreshPeriod(Duration.ofMillis(1000 / dataLimitPerSecond))
            .timeoutDuration(Duration.ofMillis(rateLimitTimeoutMs))
            .build();
        return RateLimiterRegistry.of(config).rateLimiter("dhanDataRateLimiter");
    }
}
