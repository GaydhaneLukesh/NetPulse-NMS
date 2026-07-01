package com.netpulse.nms.controller;

import com.netpulse.nms.dto.ScanResponseDTO;
import com.netpulse.nms.dto.NetworkElementResponseDTO;
import com.netpulse.nms.entity.DiscoveryJob;
import com.netpulse.nms.repository.NetworkElementRepository;
import com.netpulse.nms.service.DiscoveryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/discovery")
@RequiredArgsConstructor
public class DiscoveryController {

    private final DiscoveryService discoveryService;

    private final NetworkElementRepository networkElementRepository;

    @PostMapping("/scan")
    public ResponseEntity<ScanResponseDTO> scanSubnet(
            @RequestParam String subnet
    ) {

        return ResponseEntity.accepted()
                .body(
                        discoveryService.triggerSubnetScan(subnet)
                );
    }

    @GetMapping("/elements")
    public ResponseEntity<List<NetworkElementResponseDTO>> listDiscoveredElements() {

        return ResponseEntity.ok(networkElementRepository.findAllProjected());
    }

    @GetMapping("/jobs/{jobId}")
    public ResponseEntity<DiscoveryJob> getDiscoveryJob(
            @PathVariable UUID jobId
    ) {

        return discoveryService.findJob(jobId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/elements/jobs/{jobId}")
    public ResponseEntity<List<NetworkElementResponseDTO>> getElementsByJobId(@PathVariable UUID jobId) {
        return ResponseEntity.ok(networkElementRepository.findAllByDiscoveryJobId(jobId));
    }
}
