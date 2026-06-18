package com.netpulse.nms.service;

import com.netpulse.nms.dto.ScanResponseDTO;
import com.netpulse.nms.entity.DiscoveryJob;
import com.netpulse.nms.repository.DiscoveryJobRepository;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DiscoveryServiceTest {

    @Test
    void triggerSubnetScanReturnsImmediatelyAndCompletesJobInBackground() throws Exception {

        DeviceScannerService scannerService = mock(DeviceScannerService.class);
        DiscoveryJobRepository jobRepository = mock(DiscoveryJobRepository.class);
        SseEmittersService sseEmittersService = mock(SseEmittersService.class);
        ExecutorService scanExecutor = Executors.newSingleThreadExecutor();
        UUID jobId = UUID.randomUUID();
        CopyOnWriteArrayList<String> savedStatuses = new CopyOnWriteArrayList<>();

        when(jobRepository.save(any(DiscoveryJob.class)))
                .thenAnswer(invocation -> {
                    DiscoveryJob job = invocation.getArgument(0);

                    if (job.getId() == null) {
                        job.setId(jobId);
                    }

                    savedStatuses.add(job.getStatus());

                    return job;
                });

        doAnswer(invocation -> null)
                .when(scannerService)
                .scanSubnet("192.168.1.0/29");

        DiscoveryService discoveryService =
                new DiscoveryService(scannerService, jobRepository, scanExecutor, sseEmittersService);

        ScanResponseDTO response =
                discoveryService.triggerSubnetScan("192.168.1.0/29");

        assertThat(response.getJobId()).isEqualTo(jobId);
        assertThat(response.getStatus()).isEqualTo("IN_PROGRESS");

        await().atMost(2, TimeUnit.SECONDS)
                .untilAsserted(() -> verify(scannerService).scanSubnet("192.168.1.0/29"));

        await().atMost(2, TimeUnit.SECONDS)
                .untilAsserted(() -> assertThat(savedStatuses).contains("COMPLETED"));

        scanExecutor.shutdownNow();
    }
}
