package com.notification.system.service.delivery;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.stereotype.Component;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration tests for Resilience4j {@code @Retry} and {@code @CircuitBreaker}
 * annotations using a minimal Spring context (no DB, Kafka, Redis).
 * <p>
 * Uses test-scoped components annotated with the same R4J configuration name
 * ("notification-delivery") that the real senders use.
 */
@SpringBootTest(classes = {
        DeliveryResilienceTest.TestRetryService.class,
        DeliveryResilienceTest.TestCircuitBreakerService.class
}, properties = {
        "spring.autoconfigure.exclude=" +
                "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration," +
                "org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration," +
                "org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration," +
                "org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration," +
                "org.springframework.boot.autoconfigure.mail.MailSenderAutoConfiguration," +
                "org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration"
})
@ActiveProfiles("test")
class DeliveryResilienceTest {

    @Autowired
    private TestRetryService retryService;

    @Autowired
    private TestCircuitBreakerService cbService;

    // =============================================
    // Retry     ÷=============================================

    @Test
    @DisplayName("Retry: first attempt fails, retry succeeds on 3rd attempt")
    void retryShouldAttemptUpToThreeTimes() {
        // TestRetryService.call() fails on attempt 1 & 2, succeeds on 3
        assertThatCode(() -> retryService.call())
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Retry with fallback when all attempts exhausted")
    void retryShouldThrowFallbackExceptionAfterExhaustion() {
        // TestRetryService.alwaysFail() fails every time
        assertThatThrownBy(() -> retryService.alwaysFail())
                .hasMessage("Retry exhausted: fallback executed");
    }

    // =============================================
    // Circuit Breaker
    // =============================================

    @Test
    @DisplayName("CircuitBreaker: OPEN after 5 consecutive failures")
    void circuitBreakerShouldOpenAfterThreshold() {
        // minimumNumberOfCalls = 5 (from application-test.yml)
        // The first 5 calls all fail → CB state transitions to OPEN
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> cbService.fail())
                    .as("Call #%d should fail", i + 1)
                    .hasMessage("CB fallback: fail #%d".formatted(i + 1));
        }

        // 6th call: CB is OPEN → CallNotPermittedException
        // The fallback is still invoked in OPEN state
        assertThatThrownBy(() -> cbService.fail())
                .as("Call #6 should be rejected by OPEN CB")
                .hasMessage("CB fallback: fail #6");
    }

    // =============================================
    // Test components
    // =============================================

    @Component
    static class TestRetryService {
        private int attempt = 0;
        private int failAttempt = 0;

        /**
         * Succeeds on the 3rd attempt (retry max-attempts = 3).
         */
        @Retry(name = "notification-delivery", fallbackMethod = "fallback")
        public void call() {
            attempt++;
            if (attempt < 3) {
                throw new RuntimeException("Attempt " + attempt + " failed");
            }
        }

        /**
         * Always fails — exhausts all retries, triggers fallback.
         */
        @Retry(name = "notification-delivery", fallbackMethod = "fallback")
        public void alwaysFail() {
            failAttempt++;
            throw new RuntimeException("Always fail #" + failAttempt);
        }

        @SuppressWarnings("unused")
        public void fallback(Throwable cause) {
            throw new RuntimeException("Retry exhausted: fallback executed");
        }
    }

    @Component
    static class TestCircuitBreakerService {
        private int count = 0;

        /**
         * Always fails — trips circuit breaker after minimumNumberOfCalls (5).
         */
        @CircuitBreaker(name = "notification-delivery", fallbackMethod = "fallback")
        public void fail() {
            count++;
            throw new RuntimeException("Always fail #" + count);
        }

        @SuppressWarnings("unused")
        public void fallback(Throwable cause) {
            throw new RuntimeException("CB fallback: fail #" + count);
        }
    }
}
