package com.netpulse.nms.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Service
@RequiredArgsConstructor
@Slf4j
public class DeviceScannerService {

    private final NetworkProbeService probeService;
    private final SubnetService subnetService;
    private final Executor deviceProbeExecutor;

    public void scanSubnet(String subnet, UUID jobId) {
        List<String> ips = subnetService.getUsableIps(subnet);

        List<CompletableFuture<Void>> futures = ips.stream()
                .map(ip -> CompletableFuture.runAsync(
                        () -> probeService.pingAndRegister(ip, jobId),
                        deviceProbeExecutor
                ).exceptionally(ex -> {
                    log.error("Probe failed for ip {} in subnet {}", ip, subnet, ex);
                    return null;
                }))
                .toList();

        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();

        log.info("Completed subnet scan for {} with {} IPs", subnet, ips.size());
    }
}
