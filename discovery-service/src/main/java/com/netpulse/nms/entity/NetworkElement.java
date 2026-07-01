package com.netpulse.nms.entity;

import com.netpulse.nms.enums.DeviceStatus;
import com.netpulse.nms.enums.VendorType;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "network_elements")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NetworkElement {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private String name;

    @Column(name = "ip_address", unique = true, nullable = false)
    private String ipAddress;

    @Enumerated(EnumType.STRING)
    private VendorType vendor;

    private String softwareVersion;

    @Enumerated(EnumType.STRING)
    private DeviceStatus status;

    private Integer cpuUsage;

    private Integer memoryUsage;

    private LocalDateTime lastPolledAt;

    private LocalDateTime createdAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "discovery_job_id", nullable=false)
    private DiscoveryJob discoveryJob;
}
