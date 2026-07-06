package com.netpulse.nms.service;

import com.netpulse.nms.entity.NetworkElement;
import com.netpulse.nms.entity.DiscoveryJob;
import com.netpulse.nms.enums.DeviceStatus;
import com.netpulse.nms.enums.VendorType;
import com.netpulse.nms.repository.DiscoveryJobRepository;
import com.netpulse.nms.repository.NetworkElementRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NetworkProbeServiceTest {

    private static final UUID JOB_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @Test
    void pingAndRegisterSavesUnreachableDeviceWhenPingFails() {

        NetworkElementRepository repository = mock(NetworkElementRepository.class);
        DiscoveryJobRepository discoveryJobRepository = mock(DiscoveryJobRepository.class);
        OutboxEventService outboxEventService = mock(OutboxEventService.class);
        SseEmittersService sseEmittersService = mock(SseEmittersService.class);
        NetworkDiscoverySimulator simulator = mock(NetworkDiscoverySimulator.class);

        when(repository.findByIpAddress("192.168.1.5"))
                .thenReturn(Optional.empty());
        when(discoveryJobRepository.getReferenceById(JOB_ID))
                .thenReturn(DiscoveryJob.builder().id(JOB_ID).build());
        when(simulator.isEnabled()).thenReturn(false);
        when(simulator.getFallbackVendor()).thenReturn(VendorType.CISCO);

        ApplicationContext applicationContext = mock(ApplicationContext.class);
        NetworkProbeService probeService =
                new TestNetworkProbeService(repository, discoveryJobRepository, outboxEventService, sseEmittersService, simulator, applicationContext, false);
        when(applicationContext.getBean(NetworkProbeService.class)).thenReturn(probeService);

        probeService.pingAndRegister("192.168.1.5", JOB_ID);

        verify(repository).save(argThat(element ->
                "192.168.1.5".equals(element.getIpAddress())
                        && element.getStatus() == DeviceStatus.UNREACHABLE
                        && element.getDiscoveryJob() != null
        ));
    }

    @Test
    void pingAndRegisterUpdatesExistingReachableDeviceAsActive() {

        NetworkElementRepository repository = mock(NetworkElementRepository.class);
        DiscoveryJobRepository discoveryJobRepository = mock(DiscoveryJobRepository.class);
        OutboxEventService outboxEventService = mock(OutboxEventService.class);
        SseEmittersService sseEmittersService = mock(SseEmittersService.class);
        NetworkDiscoverySimulator simulator = mock(NetworkDiscoverySimulator.class);

        when(repository.findByIpAddress("192.168.1.2"))
                .thenReturn(Optional.of(NetworkElement.builder()
                        .ipAddress("192.168.1.2")
                        .status(DeviceStatus.UNREACHABLE)
                        .build()));
        when(discoveryJobRepository.getReferenceById(JOB_ID))
                .thenReturn(DiscoveryJob.builder().id(JOB_ID).build());
        when(simulator.isEnabled()).thenReturn(false);
        when(simulator.getFallbackVendor()).thenReturn(VendorType.JUNIPER);

        ApplicationContext applicationContext = mock(ApplicationContext.class);
        NetworkProbeService probeService =
                new TestNetworkProbeService(repository, discoveryJobRepository, outboxEventService, sseEmittersService, simulator, applicationContext, true);
        when(applicationContext.getBean(NetworkProbeService.class)).thenReturn(probeService);

        probeService.pingAndRegister("192.168.1.2", JOB_ID);

        verify(repository).save(argThat(element ->
                "192.168.1.2".equals(element.getIpAddress())
                        && element.getStatus() == DeviceStatus.ACTIVE
                        && element.getVendor() == VendorType.JUNIPER
                        && element.getDiscoveryJob() != null
        ));
    }

    private static class TestNetworkProbeService extends NetworkProbeService {

        private final boolean reachable;

        TestNetworkProbeService(
                NetworkElementRepository repository,
                DiscoveryJobRepository discoveryJobRepository,
                OutboxEventService outboxEventService,
                SseEmittersService sseEmittersService,
                NetworkDiscoverySimulator simulator,
                ApplicationContext applicationContext,
                boolean reachable
        ) {
            super(repository, discoveryJobRepository, outboxEventService, sseEmittersService, simulator, applicationContext);
            this.reachable = reachable;
        }

        @Override
        boolean isReachable(String ipAddress) {
            return reachable;
        }
    }
}
