package com.netpulse.nms.dto;

import lombok.*;

import java.util.UUID;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class ScanResponseDTO {

    private UUID jobId;

    private String status;
}