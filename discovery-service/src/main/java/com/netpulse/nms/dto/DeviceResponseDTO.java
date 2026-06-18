package com.netpulse.nms.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class DeviceResponseDTO {

    private String ipAddress;

    private String vendor;

    private String status;
}