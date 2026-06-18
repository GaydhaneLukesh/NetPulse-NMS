package com.netpulse.nms.repository;

import com.netpulse.nms.entity.DiscoveryJob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface DiscoveryJobRepository
        extends JpaRepository<DiscoveryJob, UUID> {
}