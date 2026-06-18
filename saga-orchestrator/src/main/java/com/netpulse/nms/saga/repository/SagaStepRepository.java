package com.netpulse.nms.saga.repository;

import com.netpulse.nms.saga.entity.SagaStep;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface SagaStepRepository extends JpaRepository<SagaStep, UUID> {
    List<SagaStep> findAllBySagaId(UUID sagaId);
}
