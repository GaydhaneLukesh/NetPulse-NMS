package com.netpulse.nms.service;

import com.netpulse.nms.dto.ScanResponseDTO;
import com.netpulse.nms.entity.DiscoveryJob;
import com.netpulse.nms.enums.DiscoveryJobStatus;
import com.netpulse.nms.repository.DiscoveryJobRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;

@Service
@RequiredArgsConstructor
@Slf4j
public class DiscoveryService {

    private final DeviceScannerService scannerService;
    private final DiscoveryJobRepository jobRepository;
    private final Executor discoveryJobExecutor;
    private final SseEmittersService sseEmittersService;

    public ScanResponseDTO triggerSubnetScan(String subnet) {
        DiscoveryJob job = DiscoveryJob.builder()
                .subnet(subnet)
                .status(DiscoveryJobStatus.IN_PROGRESS.name())
                .startedAt(LocalDateTime.now())
                .build();

        jobRepository.save(job);

        sseEmittersService.broadcast(
                "system",
                "Discovery job " + job.getId() + " started scanning subnet " + subnet
        );

        discoveryJobExecutor.execute(() -> runScan(job, subnet));

        return ScanResponseDTO.builder()
                .jobId(job.getId())
                .status(job.getStatus())
                .build();
    }

    private void runScan(DiscoveryJob job, String subnet) {
        try {
            scannerService.scanSubnet(subnet, job.getId());
            job.setStatus(DiscoveryJobStatus.COMPLETED.name());
            sseEmittersService.broadcast(
                    "system",
                    "Discovery job " + job.getId() + " completed"
            );
        } catch (Exception ex) {
            log.error("Discovery job {} failed for subnet {}", job.getId(), subnet, ex);
            job.setStatus(DiscoveryJobStatus.FAILED.name());
            sseEmittersService.broadcast(
                    "system",
                    "Discovery job " + job.getId() + " failed"
            );
        } finally {
            job.setCompletedAt(LocalDateTime.now());
            jobRepository.save(job);
        }
    }

    public Optional<DiscoveryJob> findJob(UUID jobId) {
        return jobRepository.findById(jobId);
    }
}
