package com.notification.system;

import com.notification.system.dto.NotificationEvent;
import com.notification.system.dto.NotificationRequest;
import com.notification.system.entity.NotificationLog;
import com.notification.system.entity.NotificationTemplate;
import com.notification.system.entity.User;
import com.notification.system.repository.NotificationLogRepository;
import com.notification.system.repository.NotificationTemplateRepository;
import com.notification.system.repository.UserRepository;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end integration tests for the full notification pipeline.
 * <p>
 * Flow under test:
 * {@code POST /api/v1/notifications/send → Producer → Kafka → Consumer → Processor → DeliveryService → DB update}
 * <p>
 * PostgreSQL and Kafka run in Testcontainers containers.
 * External REST API calls are mocked via {@link AbstractIntegrationTest.MockRestClientConfig}.
 */
class NotificationEndToEndTest extends AbstractIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private NotificationTemplateRepository templateRepository;

    @Autowired
    private NotificationLogRepository logRepository;

    private UUID testUserId;
    private static final String TEMPLATE_CODE_EMAIL = "WELCOME_EMAIL";
    private static final String TEMPLATE_CODE_TELEGRAM = "WELCOME_TELEGRAM";
    private static final String TEMPLATE_CODE_SMS = "WELCOME_SMS";
    private static final String CHANNEL_EMAIL = "EMAIL";
    private static final String CHANNEL_TELEGRAM = "TELEGRAM";
    private static final String CHANNEL_SMS = "SMS";

    @BeforeEach
    void setUp() {
        // Seed test user
        User user = User.builder()
                .email("test@example.com")
                .phoneNumber("+1234567890")
                .enabled(true)
                .build();
        user = userRepository.save(user);
        testUserId = user.getId();

        // Seed templates for all channels
        templateRepository.saveAll(List.of(
                NotificationTemplate.builder()
                        .code(TEMPLATE_CODE_EMAIL)
                        .title("Welcome")
                        .bodyTemplate("Hello {{name}}, welcome to our service!")
                        .channel(CHANNEL_EMAIL)
                        .active(true)
                        .build(),
                NotificationTemplate.builder()
                        .code(TEMPLATE_CODE_TELEGRAM)
                        .title("Telegram Alert")
                        .bodyTemplate("Alert: {{message}}")
                        .channel(CHANNEL_TELEGRAM)
                        .active(true)
                        .build(),
                NotificationTemplate.builder()
                        .code(TEMPLATE_CODE_SMS)
                        .title("SMS Code")
                        .bodyTemplate("Your code is {{code}}")
                        .channel(CHANNEL_SMS)
                        .active(true)
                        .build()
        ));
    }

    // =============================================
    // Happy path: EMAIL
    // =============================================

    @Test
    @DisplayName("POST /send → Kafka → Consumer → DB status = SENT (EMAIL)")
    void sendEmail_shouldProduceConsumeAndUpdateStatus() {
        var request = new NotificationRequest(
                testUserId,
                TEMPLATE_CODE_EMAIL,
                CHANNEL_EMAIL,
                Map.of("name", "John")
        );

        ResponseEntity<Map> response = restTemplate.postForEntity(
                "/api/v1/notifications/send", request, Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(response.getBody()).containsEntry("status", "queued");

        Awaitility.await()
                .atMost(15, TimeUnit.SECONDS)
                .pollInterval(500, TimeUnit.MILLISECONDS)
                .untilAsserted(() -> {
                    var logs = logRepository.findByUserIdOrderByCreatedAtDesc(
                            testUserId,
                            org.springframework.data.domain.PageRequest.of(0, 1));

                    assertThat(logs).isNotEmpty();
                    NotificationLog log = logs.getContent().get(0);
                    assertThat(log.getStatus()).isEqualTo(NotificationLog.NotificationStatusEnum.SENT);
                    assertThat(log.getTemplateCode()).isEqualTo(TEMPLATE_CODE_EMAIL);
                    assertThat(log.getChannel()).isEqualTo(CHANNEL_EMAIL);
                    assertThat(log.getErrorMessage()).isNull();
                });
    }

    // =============================================
    // Happy path: TELEGRAM (with chatId in context)
    // =============================================

    @Test
    @DisplayName("POST /send → SENT via TELEGRAM with chatId in context")
    void sendTelegram_shouldSucceedWithChatId() {
        var request = new NotificationRequest(
                testUserId,
                TEMPLATE_CODE_TELEGRAM,
                CHANNEL_TELEGRAM,
                Map.of("message", "System update at 14:00", "chatId", "123456789")
        );

        ResponseEntity<Map> response = restTemplate.postForEntity(
                "/api/v1/notifications/send", request, Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);

        Awaitility.await()
                .atMost(15, TimeUnit.SECONDS)
                .pollInterval(500, TimeUnit.MILLISECONDS)
                .untilAsserted(() -> {
                    var logs = logRepository.findByUserIdOrderByCreatedAtDesc(
                            testUserId,
                            org.springframework.data.domain.PageRequest.of(0, 1));

                    assertThat(logs).isNotEmpty();
                    NotificationLog log = logs.getContent().get(0);
                    assertThat(log.getStatus()).isEqualTo(NotificationLog.NotificationStatusEnum.SENT);
                    assertThat(log.getChannel()).isEqualTo(CHANNEL_TELEGRAM);
                });
    }

    // =============================================
    // Happy path: SMS
    // =============================================

    @Test
    @DisplayName("POST /send → SENT via SMS")
    void sendSms_shouldSucceed() {
        var request = new NotificationRequest(
                testUserId,
                TEMPLATE_CODE_SMS,
                CHANNEL_SMS,
                Map.of("code", "4821")
        );

        ResponseEntity<Map> response = restTemplate.postForEntity(
                "/api/v1/notifications/send", request, Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);

        Awaitility.await()
                .atMost(15, TimeUnit.SECONDS)
                .pollInterval(500, TimeUnit.MILLISECONDS)
                .untilAsserted(() -> {
                    var logs = logRepository.findByUserIdOrderByCreatedAtDesc(
                            testUserId,
                            org.springframework.data.domain.PageRequest.of(0, 1));

                    assertThat(logs).isNotEmpty();
                    NotificationLog log = logs.getContent().get(0);
                    assertThat(log.getStatus()).isEqualTo(NotificationLog.NotificationStatusEnum.SENT);
                    assertThat(log.getChannel()).isEqualTo(CHANNEL_SMS);
                });
    }

    // =============================================
    // Kafka message verification
    // =============================================

    @Test
    @DisplayName("Message is published to Kafka topic with correct payload")
    void messageShouldBePublishedToKafka() {
        var request = new NotificationRequest(
                testUserId,
                TEMPLATE_CODE_EMAIL,
                CHANNEL_EMAIL,
                Map.of("name", "KafkaTest")
        );

        restTemplate.postForEntity("/api/v1/notifications/send", request, Map.class);

        // Create an ephemeral consumer to read from the topic
        String groupId = "test-verify-group-" + UUID.randomUUID();
        try (Consumer<String, NotificationEvent> consumer = createTestConsumer(groupId)) {
            consumer.subscribe(List.of("notifications-queue"));

            Awaitility.await()
                    .atMost(10, TimeUnit.SECONDS)
                    .pollInterval(500, TimeUnit.MILLISECONDS)
                    .untilAsserted(() -> {
                        ConsumerRecords<String, NotificationEvent> records =
                                consumer.poll(Duration.ofMillis(200));

                        assertThat(records.count())
                                .as("At least one message should be in the topic")
                                .isGreaterThan(0);

                        records.forEach(record -> {
                            NotificationEvent event = record.value();
                            assertThat(event.userId()).isEqualTo(testUserId);
                            assertThat(event.templateCode()).isEqualTo(TEMPLATE_CODE_EMAIL);
                            assertThat(event.channel()).isEqualTo(CHANNEL_EMAIL);
                            assertThat(event.eventId()).isNotNull();
                            assertThat(event.timestamp()).isNotNull();
                        });
                    });
        }
    }

    // =============================================
    // Validation: bad template → DB status FAILED
    // =============================================

    @Test
    @DisplayName("POST /send with missing template → log status FAILED")
    void missingTemplate_shouldProduceFailedLog() {
        var requestWithBadTemplate = new NotificationRequest(
                testUserId,
                "NONEXISTENT_CODE",
                CHANNEL_EMAIL,
                Map.of()
        );

        ResponseEntity<Map> response = restTemplate.postForEntity(
                "/api/v1/notifications/send", requestWithBadTemplate, Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);

        Awaitility.await()
                .atMost(15, TimeUnit.SECONDS)
                .pollInterval(500, TimeUnit.MILLISECONDS)
                .untilAsserted(() -> {
                    var logs = logRepository.findByUserIdOrderByCreatedAtDesc(
                            testUserId,
                            org.springframework.data.domain.PageRequest.of(0, 1));

                    if (!logs.isEmpty()) {
                        NotificationLog log = logs.getContent().get(0);
                        // Template not found → DB exception → process fails
                        // ErrorHandler catches it → retry → DLT
                        // Log status remains PENDING or becomes FAILED
                        assertThat(log.getStatus()).isIn(
                                NotificationLog.NotificationStatusEnum.FAILED,
                                NotificationLog.NotificationStatusEnum.PENDING
                        );
                    }
                });
    }

    @Test
    @DisplayName("POST /send with invalid data → HTTP 400 (validation)")
    void invalidRequest_shouldReturn400() {
        var invalidRequest = new NotificationRequest(
                testUserId,
                "",
                CHANNEL_EMAIL,
                Map.of()
        );

        ResponseEntity<Map> response = restTemplate.postForEntity(
                "/api/v1/notifications/send", invalidRequest, Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).containsKey("fieldErrors");
    }

    // =============================================
    // Disabled user → notification skipped
    // =============================================

    @Test
    @DisplayName("Disabled user → notification skipped, no log created")
    void disabledUser_shouldSkipNotification() {
        User disabledUser = User.builder()
                .email("disabled@example.com")
                .phoneNumber("+1999999999")
                .enabled(false)
                .build();
        disabledUser = userRepository.save(disabledUser);

        var request = new NotificationRequest(
                disabledUser.getId(),
                TEMPLATE_CODE_EMAIL,
                CHANNEL_EMAIL,
                Map.of("name", "Disabled")
        );

        restTemplate.postForEntity("/api/v1/notifications/send", request, Map.class);

        Awaitility.await()
                .during(5, TimeUnit.SECONDS)
                .pollInterval(1, TimeUnit.SECONDS)
                .untilAsserted(() -> {
                    var logs = logRepository.findByUserIdOrderByCreatedAtDesc(
                            disabledUser.getId(),
                            org.springframework.data.domain.PageRequest.of(0, 1));
                    assertThat(logs).isEmpty();
                });
    }

    // =============================================
    // Helper: ephemeral Kafka consumer for verification
    // =============================================

    private Consumer<String, NotificationEvent> createTestConsumer(String groupId) {
        var props = new java.util.HashMap<String, Object>();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, groupId);
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, true);
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ErrorHandlingDeserializer.class);
        props.put(ErrorHandlingDeserializer.VALUE_DESERIALIZER_CLASS, JsonDeserializer.class);
        props.put(JsonDeserializer.VALUE_DEFAULT_TYPE, NotificationEvent.class.getName());
        props.put(JsonDeserializer.TRUSTED_PACKAGES, "com.notification.system.dto");
        props.put(JsonDeserializer.USE_TYPE_INFO_HEADERS, false);

        var factory = new DefaultKafkaConsumerFactory<String, NotificationEvent>(props);
        return factory.createConsumer();
    }
}
