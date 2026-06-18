package com.netpulse.nms.repository;

import com.netpulse.nms.entity.NetworkElement;
import com.netpulse.nms.enums.DeviceStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NetworkElementRepository
        extends JpaRepository<NetworkElement, UUID> {

    Optional<NetworkElement> findByIpAddress(String ipAddress);

    List<NetworkElement> findAllByStatus(DeviceStatus status);

    List<NetworkElement> findAllByDiscoveryJobId(UUID jobId);
}