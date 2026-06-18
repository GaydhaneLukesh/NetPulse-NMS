package com.netpulse.nms.saga.entity;

import com.netpulse.nms.saga.enums.SagaStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "config_sagas")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SagaLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SagaStatus status;

    @Column(name = "new_config", nullable = false, columnDefinition = "TEXT")
    private String newConfig;

    @Column(name = "rollback_config", nullable = false, columnDefinition = "TEXT")
    private String rollbackConfig;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
