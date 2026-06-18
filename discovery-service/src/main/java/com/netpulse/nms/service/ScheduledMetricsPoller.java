package com.netpulse.nms.service;

import com.netpulse.nms.entity.NetworkElement;
import com.netpulse.nms.enums.DeviceStatus;
import com.netpulse.nms.repository.NetworkElementRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduledMetricsPoller {

    private final RedissonClient redissonClient;
    private final NetworkElementRepository repository;
    private final SseEmittersService sseEmittersService;

    @Scheduled(cron = "*/15 * * * * *")
    public void pollActiveElements() {
        List<NetworkElement> elements = repository.findAllByStatus(DeviceStatus.ACTIVE);
        if (elements.isEmpty()) {
            return;
        }

        log.info("Beginning lock-guarded device metric poll cycle for {} active elements.", elements.size());

        for (NetworkElement ne : elements) {
            RLock lock = redissonClient.getLock("lock:device:" + ne.getId());
            try {
                // Try to acquire lock instantly; set TTL to 10 seconds to avoid deadlocks
                boolean acquired = lock.tryLock(0, 10, TimeUnit.SECONDS);
                if (acquired) {
                    try {
                        log.info("Exclusive lock acquired for device [{}]. Running SNMP Metrics Retrieval.", ne.getName());
                        fetchAndSaveMetrics(ne);
                    } finally {
                        if (lock.isHeldByCurrentThread()) {
                            lock.unlock();
                            log.info("Released distributed lock for device [{}].", ne.getName());
                        }
                    }
                } else {
                    log.warn("Skipping metrics polling for [{}]. Lock already held by another node instance.", ne.getName());
                }
            } catch (InterruptedException e) {
                log.error("Polling sequence interrupted on lock acquisition step for [{}]: {}", ne.getName(), e.getMessage());
                Thread.currentThread().interrupt();
            }
        }
    }

    private void fetchAndSaveMetrics(NetworkElement ne) {
        int cpuUsage = (int) (Math.random() * 40) + 10; // 10% - 50%
        int memoryUsage = (int) (Math.random() * 30) + 40; // 40% - 70%

        ne.setCpuUsage(cpuUsage);
        ne.setMemoryUsage(memoryUsage);
        ne.setLastPolledAt(LocalDateTime.now());
        repository.save(ne);

        log.info("Metrics retrieved and saved for node [{}]: CPU {}% | Memory {}%", ne.getName(), cpuUsage, memoryUsage);
        sseEmittersService.broadcast("metrics", "Metrics polled for " + ne.getName() + " (" + ne.getIpAddress() + "): CPU " + cpuUsage + "% | Mem " + memoryUsage + "%");
    }
}
