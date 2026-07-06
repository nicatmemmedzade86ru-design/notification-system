package com.notification.system;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/**
 * Base class for all integration tests.
 * <p>
 * Uses Testcontainers with @ServiceConnection (Spring Boot 3.1+) for
 * automatic data source and Kafka configuration.
 * <p>
 * Containers are shared across tests (static) and reused via Ryuk cleanup.
 * <p>
 * External API calls via RestClient are mocked so delivery tests
 * don't require running third-party services.
 */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@ContextConfiguration(classes = AbstractIntegrationTest.MockRestClientConfig.class)
public abstract class AbstractIntegrationTest {

    private static final DockerImageName POSTGRES_IMAGE =
            DockerImageName.parse("postgres:16-alpine");
    private static final DockerImageName KAFKA_IMAGE =
            DockerImageName.parse("confluentinc/cp-kafka:7.9.0");

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(POSTGRES_IMAGE)
            .withDatabaseName("test_notification_db")
            .withUsername("test")
            .withPassword("test");

    @Container
    @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer(KAFKA_IMAGE);

    /**
     * Fallback: if @ServiceConnection doesn't resolve, push container URLs
     * directly into Spring Environment.
     */
    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("kafka.bootstrap-servers", kafka::getBootstrapServers);
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
    }

    /**
     * Mocks RestClient.Builder so all senders use a mock RestClient
     * that succeeds by default (200 OK with empty body).
     */
    @Configuration
    static class MockRestClientConfig {

        @Bean
        @Primary
        public RestClient.Builder testRestClientBuilder() {
            RestClient.Builder builder = mock(RestClient.Builder.class);
            RestClient mockClient = mock(RestClient.class);
            RestClient.RequestBodyUriSpec uriSpec = mock(RestClient.RequestBodyUriSpec.class);
            RestClient.ResponseSpec responseSpec = mock(RestClient.ResponseSpec.class);

            // Fluent chain: builder → mock RestClient
            given(builder.baseUrl(anyString())).willReturn(builder);
            given(builder.defaultHeader(anyString(), anyString())).willReturn(builder);
            given(builder.build()).willReturn(mockClient);

            // Fluent chain: mockClient.post() → .body() → .retrieve() → .toBodilessEntity()
            given(mockClient.post()).willReturn(uriSpec);
            given(uriSpec.uri(anyString())).willReturn(uriSpec);
            given(uriSpec.body(any())).willReturn(uriSpec);
            given(uriSpec.retrieve()).willReturn(responseSpec);
            given(responseSpec.toBodilessEntity()).willReturn(null);

            return builder;
        }
    }
}
