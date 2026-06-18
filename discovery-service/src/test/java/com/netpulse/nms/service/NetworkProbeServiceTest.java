package com.netpulse.nms.service;

import com.netpulse.nms.entity.NetworkElement;
import com.netpulse.nms.enums.DeviceStatus;
import com.netpulse.nms.enums.VendorType;
import com.netpulse.nms.repository.NetworkElementRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NetworkProbeServiceTest {

    @Test
    void pingAndRegisterSavesUnreachableDeviceWhenPingFails() {

        NetworkElementRepository repository = mock(NetworkElementRepository.class);
        OutboxEventService outboxEventService = mock(OutboxEventService.class);
        SseEmittersService sseEmittersService = mock(SseEmittersService.class);

        when(repository.findByIpAddress("192.168.1.5"))
                .thenReturn(Optional.empty());

        NetworkProbeService probeService =
                new TestNetworkProbeService(repository, outboxEventService, sseEmittersService, false);

        probeService.pingAndRegister("192.168.1.5");

        verify(repository).save(argThat(element ->
                "192.168.1.5".equals(element.getIpAddress())
                        && element.getStatus() == DeviceStatus.UNREACHABLE
        ));
    }

    @Test
    void pingAndRegisterUpdatesExistingReachableDeviceAsActive() {

        NetworkElementRepository repository = mock(NetworkElementRepository.class);
        OutboxEventService outboxEventService = mock(OutboxEventService.class);
        SseEmittersService sseEmittersService = mock(SseEmittersService.class);

        when(repository.findByIpAddress("192.168.1.2"))
                .thenReturn(Optional.of(NetworkElement.builder()
                        .ipAddress("192.168.1.2")
                        .status(DeviceStatus.UNREACHABLE)
                        .build()));

        NetworkProbeService probeService =
                new TestNetworkProbeService(repository, outboxEventService, sseEmittersService, true);

        probeService.pingAndRegister("192.168.1.2");

        verify(repository).save(argThat(element ->
                "192.168.1.2".equals(element.getIpAddress())
                        && element.getStatus() == DeviceStatus.ACTIVE
                        && element.getVendor() == VendorType.JUNIPER
        ));
    }

    private static class TestNetworkProbeService extends NetworkProbeService {

        private final boolean reachable;

        TestNetworkProbeService(
                NetworkElementRepository repository,
                OutboxEventService outboxEventService,
                SseEmittersService sseEmittersService,
                boolean reachable
        ) {
            super(repository, outboxEventService, sseEmittersService);
            this.reachable = reachable;
        }

        @Override
        boolean isReachable(String ipAddress) {

            return reachable;
        }
    }
}
