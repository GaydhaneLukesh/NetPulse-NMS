package com.netpulse.nms.saga.enums;

public enum SagaStatus {
    PENDING,
    APPLYING,
    APPLIED,
    ROLLBACK_INITIATED,
    ROLLED_BACK,
    ROLLED_BACK_FAILED
}
