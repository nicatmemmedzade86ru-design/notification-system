package com.notification.system.config;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.retry.RetryRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Resilience4j programmatic configuration.
 * <p>
 * Annotations (@Retry, @CircuitBreaker) rely on AOP proxies which can be
 * bypassed when calling methods within the same class. Programmatic registry
 * gives explicit control and makes the circuit breaker state observable.
 * <p>
 * CircuitBreaker event publisher is wired to SLF4J for observability.
 */
@Slf4j
@Configuration
public class Resilience4jConfig {

    // =============================================
    // Retry
    // =============================================

    @Bean
    public RetryRegistry retryRegistry() {
        RetryConfig config = RetryConfig.custom()
                .maxAttempts(3)
                .waitDuration(Duration.ofSeconds(2))
                .retryExceptions(
                        java.io.IOException.class,
                        java.net.SocketTimeoutException.class,
                        org.springframework.web.client.ResourceAccessException.class
                )
                .ignoreExceptions(
                        com.notification.system.service.delivery.DeliveryException.class
                )
                .failAfterMaxAttempts(true)
                .build();

        RetryRegistry registry = RetryRegistry.of(config);

        registry.getEventPublisher().onEvent(event ->
                log.debug("Retry event [{}]: {}", event.getEventType(), event.getName()));

        return registry;
    }

    @Bean
    public Retry notificationRetry(RetryRegistry registry) {
        return registry.retry("notification-delivery");
    }

    // =============================================
    // CircuitBreaker
    // =============================================

    @Bean
    public CircuitBreakerRegistry circuitBreakerRegistry() {
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .failureRateThreshold(50)                           // 50% failures → OPEN
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(10)                              // last 10 calls
                .minimumNumberOfCalls(5)                            // at least 5 calls before evaluation
                .waitDurationInOpenState(Duration.ofSeconds(30))    // 30s half-open recovery
                .permittedNumberOfCallsInHalfOpenState(3)
                .recordExceptions(
                        java.io.IOException.class,
                        java.net.SocketTimeoutException.class,
                        org.springframework.web.client.ResourceAccessException.class
                )
                .ignoreExceptions(
                        com.notification.system.service.delivery.DeliveryException.class
                )
                .build();

        CircuitBreakerRegistry registry = CircuitBreakerRegistry.of(config);

        // Wire circuit breaker state changes to SLF4J
        registry.getEventPublisher()
                .onEntryAdded(addedEvent -> {
                    CircuitBreaker cb = addedEvent.getAddedEntry();
                    cb.getEventPublisher().onStateTransition(event ->
                            log.warn("⚡ CircuitBreaker [{}] state change: {} → {}",
                                    event.getCircuitBreakerName(),
                                    event.getStateTransition().getFromState(),
                                    event.getStateTransition().getToState()));
                    cb.getEventPublisher().onError(event ->
                            log.error("CircuitBreaker [{}] error: {} (duration={}ms)",
                                    event.getCircuitBreakerName(),
                                    event.getEventType(),
                                    event.getElapsedDuration().toMillis()));
                    cb.getEventPublisher().onCallNotPermittedException(event ->
                            log.error("🔥 CircuitBreaker [{}] OPEN — call rejected immediately",
                                    event.getCircuitBreakerName()));
                })
                .onEntryRemoved(removedEvent ->
                        log.info("CircuitBreaker [{}] removed", removedEvent.getRemovedEntry().getName()));

        return registry;
    }

    @Bean
    public CircuitBreaker notificationCircuitBreaker(CircuitBreakerRegistry registry) {
        return registry.circuitBreaker("notification-delivery");
    }
}
