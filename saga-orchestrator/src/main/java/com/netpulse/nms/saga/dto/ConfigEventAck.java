package com.netpulse.nms.saga.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConfigEventAck implements Serializable {
    private static final long serialVersionUID = 1L;

    private UUID sagaId;
    private UUID elementId;
    private boolean success;
    private String errorMessage;
}
