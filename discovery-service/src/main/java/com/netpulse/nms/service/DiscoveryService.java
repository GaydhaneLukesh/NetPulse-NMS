package com.netpulse.nms.service;

import com.netpulse.nms.dto.ScanResponseDTO;
import com.netpulse.nms.entity.DiscoveryJob;
import com.netpulse.nms.repository.DiscoveryJobRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DiscoveryService {

    private final DeviceScannerService scannerService;

    private final DiscoveryJobRepository jobRepository;

    private final ExecutorService scanExecutor;

    private final SseEmittersService sseEmittersService;

    public ScanResponseDTO triggerSubnetScan(
            String subnet
    ) {

        DiscoveryJob job =
                DiscoveryJob.builder()
                        .subnet(subnet)
                        .status("IN_PROGRESS")
                        .startedAt(LocalDateTime.now())
                        .build();

        jobRepository.save(job);

        sseEmittersService.broadcast(
                "system",
                "Discovery job " + job.getId() + " started scanning subnet " + subnet
        );

        CompletableFuture.runAsync(() -> {

            try {

                scannerService.scanSubnet(subnet);
                job.setStatus("COMPLETED");
                sseEmittersService.broadcast(
                        "system",
                        "Discovery job " + job.getId() + " completed"
                );

            } catch (Exception ex) {

                job.setStatus("FAILED");
                sseEmittersService.broadcast(
                        "system",
                        "Discovery job " + job.getId() + " failed"
                );

            } finally {

                job.setCompletedAt(LocalDateTime.now());
                jobRepository.save(job);
            }
        }, scanExecutor);

        return ScanResponseDTO.builder()
                .jobId(job.getId())
                .status(job.getStatus())
                .build();
    }

    public Optional<DiscoveryJob> findJob(UUID jobId) {

        return jobRepository.findById(jobId);
    }
}
