package com.notification.system.repository;

import com.notification.system.entity.NotificationLog;
import com.notification.system.entity.NotificationLog.NotificationStatusEnum;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface NotificationLogRepository extends JpaRepository<NotificationLog, UUID> {

    Page<NotificationLog> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    List<NotificationLog> findByStatusAndRetryCountLessThan(
            NotificationStatusEnum status, int maxRetries, Pageable pageable
    );

    @Modifying
    @Query("UPDATE NotificationLog l SET l.status = :status, l.updatedAt = :now WHERE l.id = :id")
    int updateStatus(@Param("id") UUID id, @Param("status") NotificationStatusEnum status, @Param("now") Instant now);

    long countByUserIdAndCreatedAtAfter(UUID userId, Instant after);

    long countByStatusAndCreatedAtAfter(NotificationStatusEnum status, Instant after);
}
