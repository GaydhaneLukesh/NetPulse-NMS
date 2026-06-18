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
public class ConfigEvent implements Serializable {
    private static final long serialVersionUID = 1L;

    private UUID sagaId;
    private UUID elementId;
    private String commandType; // APPLY_CONFIG, ROLLBACK
    private String payload;
}
