package com.notification.system.repository;

import com.notification.system.entity.NotificationTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface NotificationTemplateRepository extends JpaRepository<NotificationTemplate, UUID> {

    Optional<NotificationTemplate> findByCodeAndChannelAndActiveTrue(String code, String channel);

    @Query("SELECT t FROM NotificationTemplate t WHERE t.code = :code AND t.active = true")
    java.util.List<NotificationTemplate> findAllActiveByCode(@Param("code") String code);

    boolean existsByCodeAndChannel(String code, String channel);
}
