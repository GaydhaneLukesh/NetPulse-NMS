package com.netpulse.nms.repository;

import com.netpulse.nms.entity.NetworkElement;
import com.netpulse.nms.enums.DeviceStatus;
import com.netpulse.nms.dto.NetworkElementResponseDTO;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NetworkElementRepository
        extends JpaRepository<NetworkElement, UUID> {

    Optional<NetworkElement> findByIpAddress(String ipAddress);

    List<NetworkElement> findAllByStatus(DeviceStatus status);

    List<NetworkElement> findAllByDiscoveryJobIsNull();

    long countByDiscoveryJobIsNull();

    @Query("""
            select new com.netpulse.nms.dto.NetworkElementResponseDTO(
                ne.id,
                ne.name,
                ne.ipAddress,
                ne.vendor,
                ne.softwareVersion,
                ne.status,
                ne.cpuUsage,
                ne.memoryUsage,
                ne.lastPolledAt,
                ne.createdAt,
                dj.id
            )
            from NetworkElement ne
            join ne.discoveryJob dj
            where dj.id = :jobId
            """)
    List<NetworkElementResponseDTO> findAllByDiscoveryJobId(@Param("jobId") UUID jobId);

    @Query("""
            select new com.netpulse.nms.dto.NetworkElementResponseDTO(
                ne.id,
                ne.name,
                ne.ipAddress,
                ne.vendor,
                ne.softwareVersion,
                ne.status,
                ne.cpuUsage,
                ne.memoryUsage,
                ne.lastPolledAt,
                ne.createdAt,
                dj.id
            )
            from NetworkElement ne
            left join ne.discoveryJob dj
            """)
    List<NetworkElementResponseDTO> findAllProjected();
}
