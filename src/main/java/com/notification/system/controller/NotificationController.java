package com.notification.system.controller;

import com.notification.system.dto.NotificationRequest;
import com.notification.system.service.NotificationProducerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/**
 * REST controller for sending notifications.
 * <p>
 * The controller validates the incoming DTO, delegates to the producer,
 * and returns 202 Accepted immediately without waiting for delivery.
 */
@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationProducerService producerService;

    @PostMapping("/send")
    public ResponseEntity<Map<String, Object>> sendNotification(
            @RequestBody @Valid NotificationRequest request
    ) {
        return producerService.send(request)
                .thenApply(result -> {
                    var event = result.getProducerRecord().value();
                    return ResponseEntity
                            .status(HttpStatus.ACCEPTED)
                            .body(Map.of(
                                    "status", "queued",
                                    "eventId", event.eventId().toString()
                            ));
                })
                .exceptionally(ex -> ResponseEntity
                        .status(HttpStatus.INTERNAL_SERVER_ERROR)
                        .body(Map.of(
                                "status", "error",
                                "message", ex.getCause() != null
                                        ? ex.getCause().getMessage()
                                        : ex.getMessage()
                        )))
                .join();
    }
}
