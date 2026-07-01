package com.netpulse.nms.service;

import com.netpulse.nms.dto.ScanResponseDTO;
import com.netpulse.nms.entity.DiscoveryJob;
import com.netpulse.nms.enums.DiscoveryJobStatus;
import com.netpulse.nms.repository.DiscoveryJobRepository;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DiscoveryServiceTest {

    private DeviceScannerService scannerService;
    private DiscoveryJobRepository jobRepository;
    private SseEmittersService sseEmittersService;
    private ExecutorService discoveryJobExecutor;
    private DiscoveryService discoveryService;

    @BeforeEach
    void setUp() {
        scannerService = mock(DeviceScannerService.class);
        jobRepository = mock(DiscoveryJobRepository.class);
        sseEmittersService = mock(SseEmittersService.class);
        discoveryJobExecutor = Executors.newSingleThreadExecutor();

        discoveryService = new DiscoveryService(
                scannerService,
                jobRepository,
                discoveryJobExecutor,
                sseEmittersService
        );

        when(jobRepository.save(any(DiscoveryJob.class))).thenAnswer(inv -> {
            DiscoveryJob job = inv.getArgument(0);
            if (job.getId() == null) {
                job.setId(UUID.randomUUID());
            }
            return job;
        });
    }

    @AfterEach
    void tearDown() {
        discoveryJobExecutor.shutdownNow();
    }

    @Test
    void shouldReturnImmediatelyAndEventuallyCompleteJob() {
        ScanResponseDTO response = discoveryService.triggerSubnetScan("192.168.1.0/29");

        assertThat(response.getJobId()).isNotNull();
        assertThat(response.getStatus()).isEqualTo(DiscoveryJobStatus.IN_PROGRESS.name());

        verify(jobRepository, atLeastOnce()).save(any(DiscoveryJob.class));
        verify(sseEmittersService).broadcast(eq("system"), contains("started scanning subnet"));

        Awaitility.await()
                .atMost(Duration.ofSeconds(3))
                .untilAsserted(() -> verify(scannerService).scanSubnet("192.168.1.0/29", response.getJobId()));

        ArgumentCaptor<DiscoveryJob> captor = ArgumentCaptor.forClass(DiscoveryJob.class);

        Awaitility.await()
                .atMost(Duration.ofSeconds(3))
                .untilAsserted(() -> {
                    verify(jobRepository, atLeast(2)).save(captor.capture());
                    DiscoveryJob finalSavedJob = captor.getAllValues().get(captor.getAllValues().size() - 1);
                    assertThat(finalSavedJob.getStatus()).isEqualTo(DiscoveryJobStatus.COMPLETED.name());
                    assertThat(finalSavedJob.getCompletedAt()).isNotNull();
                });

        verify(sseEmittersService).broadcast(eq("system"), contains("completed"));
    }

    @Test
    void shouldMarkJobFailedWhenScannerThrows() {
        doThrow(new RuntimeException("scan failed"))
                .when(scannerService).scanSubnet(eq("192.168.1.0/29"), any(UUID.class));

        ScanResponseDTO response = discoveryService.triggerSubnetScan("192.168.1.0/29");

        assertThat(response.getJobId()).isNotNull();
        assertThat(response.getStatus()).isEqualTo(DiscoveryJobStatus.IN_PROGRESS.name());

        ArgumentCaptor<DiscoveryJob> captor = ArgumentCaptor.forClass(DiscoveryJob.class);

        Awaitility.await()
                .atMost(Duration.ofSeconds(3))
                .untilAsserted(() -> {
                    verify(jobRepository, atLeast(2)).save(captor.capture());
                    DiscoveryJob finalSavedJob = captor.getAllValues().get(captor.getAllValues().size() - 1);
                    assertThat(finalSavedJob.getStatus()).isEqualTo(DiscoveryJobStatus.FAILED.name());
                    assertThat(finalSavedJob.getCompletedAt()).isNotNull();
                });

        verify(sseEmittersService).broadcast(eq("system"), contains("failed"));
    }
}
