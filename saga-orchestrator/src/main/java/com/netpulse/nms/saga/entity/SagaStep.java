package com.netpulse.nms.saga.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(name = "config_saga_steps")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SagaStep {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "saga_id", nullable = false)
    private UUID sagaId;

    @Column(name = "element_id", nullable = false)
    private UUID elementId;

    @Column(nullable = false, length = 30)
    private String status; // PENDING, APPLIED, FAILED, ROLLED_BACK

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;
}
