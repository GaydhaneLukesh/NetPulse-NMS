package com.netpulse.nms.service;

import com.netpulse.nms.entity.DiscoveryJob;
import com.netpulse.nms.entity.NetworkElement;
import com.netpulse.nms.enums.DiscoveryJobStatus;
import com.netpulse.nms.repository.DiscoveryJobRepository;
import com.netpulse.nms.repository.NetworkElementRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class DiscoveryJobBackfillService implements ApplicationRunner {

    private static final String LEGACY_BACKFILL_SUBNET = "LEGACY_BACKFILL";

    private final DiscoveryJobRepository discoveryJobRepository;
    private final NetworkElementRepository networkElementRepository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        long orphanCount = networkElementRepository.countByDiscoveryJobIsNull();
        if (orphanCount == 0) {
            return;
        }

        DiscoveryJob backfillJob = discoveryJobRepository.save(
                DiscoveryJob.builder()
                        .subnet(LEGACY_BACKFILL_SUBNET)
                        .status(DiscoveryJobStatus.COMPLETED.name())
                        .startedAt(LocalDateTime.now())
                        .completedAt(LocalDateTime.now())
                        .build()
        );

        List<NetworkElement> orphanElements = networkElementRepository.findAllByDiscoveryJobIsNull();
        orphanElements.forEach(element -> element.setDiscoveryJob(backfillJob));
        networkElementRepository.saveAll(orphanElements);

        log.info(
                "Backfilled {} network elements with discovery job {}",
                orphanCount,
                backfillJob.getId()
        );
    }
}
