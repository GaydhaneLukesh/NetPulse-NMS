package com.netpulse.nms.service;

import com.netpulse.nms.util.SubnetUtility;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;

@Service
@RequiredArgsConstructor
public class DeviceScannerService {

    private final ExecutorService scanExecutor;

    private final NetworkProbeService probeService;

    public void scanSubnet(String subnet) {

        List<String> ips =
                SubnetUtility.generateIps(subnet);

        List<CompletableFuture<Void>> futures =
                ips.stream()
                        .map(ip ->
                                CompletableFuture.runAsync(
                                        () -> probeService.pingAndRegister(ip),
                                        scanExecutor
                                )
                        ).toList();

        CompletableFuture.allOf(
                futures.toArray(new CompletableFuture[0])
        ).join();
    }
}
