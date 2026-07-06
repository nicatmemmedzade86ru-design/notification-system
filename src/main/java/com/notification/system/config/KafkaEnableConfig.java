package com.notification.system.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;

/**
 * Включает поддержку @KafkaListener.
 */
@EnableKafka
@Configuration
public class KafkaEnableConfig {
}
