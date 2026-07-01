package com.netpulse.nms.dto;

import com.netpulse.nms.enums.DeviceStatus;
import com.netpulse.nms.enums.VendorType;

import java.time.LocalDateTime;
import java.util.UUID;

public record NetworkElementResponseDTO(
        UUID id,
        String name,
        String ipAddress,
        VendorType vendor,
        String softwareVersion,
        DeviceStatus status,
        Integer cpuUsage,
        Integer memoryUsage,
        LocalDateTime lastPolledAt,
        LocalDateTime createdAt,
        UUID discoveryJobId
) {
}
