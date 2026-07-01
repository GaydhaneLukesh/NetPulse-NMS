package com.netpulse.nms.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.mockito.Mockito.*;

class DeviceScannerServiceTest {

    private static final UUID JOB_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private NetworkProbeService probeService;
    private SubnetService subnetService;
    private ExecutorService deviceProbeExecutor;
    private DeviceScannerService deviceScannerService;

    @BeforeEach
    void setUp() {
        probeService = mock(NetworkProbeService.class);
        subnetService = mock(SubnetService.class);
        deviceProbeExecutor = Executors.newFixedThreadPool(4);

        deviceScannerService = new DeviceScannerService(
                probeService,
                subnetService,
                deviceProbeExecutor
        );
    }

    @AfterEach
    void tearDown() {
        deviceProbeExecutor.shutdownNow();
    }

    @Test
    void shouldProbeAllIpsReturnedBySubnetService() {
        when(subnetService.getUsableIps("192.168.1.0/29"))
                .thenReturn(List.of("192.168.1.1", "192.168.1.2", "192.168.1.3"));

        deviceScannerService.scanSubnet("192.168.1.0/29", JOB_ID);

        verify(subnetService).getUsableIps("192.168.1.0/29");
        verify(probeService).pingAndRegister("192.168.1.1", JOB_ID);
        verify(probeService).pingAndRegister("192.168.1.2", JOB_ID);
        verify(probeService).pingAndRegister("192.168.1.3", JOB_ID);
        verifyNoMoreInteractions(probeService);
    }

    @Test
    void shouldContinueWhenOneProbeFails() {
        when(subnetService.getUsableIps("192.168.1.0/29"))
                .thenReturn(List.of("192.168.1.1", "192.168.1.2", "192.168.1.3"));

        doThrow(new RuntimeException("host failed"))
                .when(probeService).pingAndRegister("192.168.1.2", JOB_ID);

        deviceScannerService.scanSubnet("192.168.1.0/29", JOB_ID);

        verify(probeService).pingAndRegister("192.168.1.1", JOB_ID);
        verify(probeService).pingAndRegister("192.168.1.2", JOB_ID);
        verify(probeService).pingAndRegister("192.168.1.3", JOB_ID);
    }
}
