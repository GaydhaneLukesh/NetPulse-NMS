package com.netpulse.nms.service;

import com.netpulse.nms.entity.NetworkElement;
import org.springframework.context.ApplicationContext;
import org.springframework.transaction.annotation.Transactional;
import com.netpulse.nms.entity.DiscoveryJob;
import com.netpulse.nms.enums.DeviceStatus;
import com.netpulse.nms.enums.VendorType;
import com.netpulse.nms.repository.DiscoveryJobRepository;
import com.netpulse.nms.repository.NetworkElementRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.InetAddress;
import java.time.LocalDateTime;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class NetworkProbeService {

    private static final String EVENT_DISCOVERED = "NE_DISCOVERED";
    private static final String EVENT_STATUS_CHANGED = "NE_STATUS_CHANGED";
    private static final String SSE_TOPIC = "ne-status";
    private static final String DEFAULT_DEVICE_NAME_PREFIX = "Device-";
    private static final String SOFTWARE_VERSION_CISCO = "IOS-XE";
    private static final String SOFTWARE_VERSION_JUNIPER = "JUNOS";
    private static final String SOFTWARE_VERSION_FALLBACK = "UNKNOWN";

    private final NetworkElementRepository repository;
    private final DiscoveryJobRepository discoveryJobRepository;
    private final OutboxEventService outboxEventService;
    private final SseEmittersService sseEmittersService;
    private final NetworkDiscoverySimulator simulator;
    private final ApplicationContext applicationContext;

    /**
     * Returns the Spring-managed proxy of this bean so that @Transactional
     * on saveNetworkElement is honoured when called from within the same class.
     * Uses ApplicationContext.getBean() to avoid a circular-reference cycle
     * that Spring Boot 3 rejects by default.
     */
    private NetworkProbeService getSelf() {
        return applicationContext.getBean(NetworkProbeService.class);
    }

    public void pingAndRegister(String ipAddress, UUID jobId) {
        validateIpAddress(ipAddress);

        try {
            ProbeResult probeResult = probe(ipAddress);
            getSelf().saveNetworkElement(ipAddress, probeResult.status(), probeResult.vendor(), jobId);
        } catch (Exception ex) {
            log.warn("Unable to connect to IP: {}", ipAddress, ex);
            getSelf().saveNetworkElement(ipAddress, DeviceStatus.UNREACHABLE, simulator.getFallbackVendor(), jobId);
        }
    }

    private ProbeResult probe(String ipAddress) throws Exception {
        if (simulator.isEnabled()) {
            NetworkDiscoverySimulator.SimulatedProbe simulatedProbe = simulator.simulateProbe(ipAddress);
            return new ProbeResult(simulatedProbe.status(), simulatedProbe.vendor());
        }

        boolean reachable = isReachable(ipAddress);
        DeviceStatus status = reachable ? DeviceStatus.ACTIVE : DeviceStatus.UNREACHABLE;
        VendorType vendor = simulator.getFallbackVendor();

        return new ProbeResult(status, vendor);
    }

    boolean isReachable(String ipAddress) throws Exception {
        InetAddress inetAddress = InetAddress.getByName(ipAddress);
        return inetAddress.isReachable(500);
    }

    @Transactional
    public void saveNetworkElement(String ipAddress, DeviceStatus status, VendorType detectedVendor, UUID jobId) {
        NetworkElement element = repository.findByIpAddress(ipAddress)
                .orElseGet(() -> NetworkElement.builder()
                        .ipAddress(ipAddress)
                        .createdAt(LocalDateTime.now())
                        .build());

        boolean isNewElement = element.getId() == null;
        DeviceStatus oldStatus = element.getStatus();

        VendorType finalVendor = resolveVendor(element, detectedVendor);

        element.setName(DEFAULT_DEVICE_NAME_PREFIX + ipAddress);
        element.setVendor(finalVendor);
        element.setStatus(status);
        element.setSoftwareVersion(resolveSoftwareVersion(finalVendor));
        element.setDiscoveryJob(resolveDiscoveryJob(jobId));
        element.setCpuUsage((int) (Math.random() * 90) + 10);
        element.setMemoryUsage((int) (Math.random() * 90) + 10);

        if (element.getCreatedAt() == null) {
            element.setCreatedAt(LocalDateTime.now());
        }

        NetworkElement savedElement = repository.save(element);

        log.info(
                "Network element {} saved with status {} and vendor {}",
                ipAddress,
                status,
                finalVendor
        );

        String eventType = determineEventType(isNewElement, oldStatus, status);
        if (eventType != null) {
            outboxEventService.recordNetworkElementEvent(savedElement, eventType);
        }

        sseEmittersService.broadcast(
                SSE_TOPIC,
                "Network element " + ipAddress + " is " + status
        );
    }

    private VendorType resolveVendor(NetworkElement existingElement, VendorType detectedVendor) {
        if (detectedVendor != null) {
            return detectedVendor;
        }
        if (existingElement.getVendor() != null) {
            return existingElement.getVendor();
        }
        return simulator.getFallbackVendor();
    }

    private DiscoveryJob resolveDiscoveryJob(UUID jobId) {
        if (jobId == null) {
            throw new IllegalArgumentException("Discovery job id must not be null");
        }

        return discoveryJobRepository.getReferenceById(jobId);
    }

    private String resolveSoftwareVersion(VendorType vendor) {
        if (vendor == null) {
            return SOFTWARE_VERSION_FALLBACK;
        }

        String vendorName = vendor.name();

        if ("CISCO".equalsIgnoreCase(vendorName)) {
            return SOFTWARE_VERSION_CISCO;
        }
        if ("JUNIPER".equalsIgnoreCase(vendorName)) {
            return SOFTWARE_VERSION_JUNIPER;
        }

        return SOFTWARE_VERSION_FALLBACK;
    }

    private String determineEventType(boolean isNewElement, DeviceStatus oldStatus, DeviceStatus newStatus) {
        if (isNewElement) {
            return EVENT_DISCOVERED;
        }
        if (oldStatus != newStatus) {
            return EVENT_STATUS_CHANGED;
        }
        return null;
    }

    private void validateIpAddress(String ipAddress) {
        if (ipAddress == null || ipAddress.isBlank()) {
            throw new IllegalArgumentException("IP address must not be null or blank");
        }

        String[] octets = ipAddress.split("\\.");
        if (octets.length != 4) {
            throw new IllegalArgumentException("Only IPv4 addresses are supported: " + ipAddress);
        }

        for (String octet : octets) {
            int value;
            try {
                value = Integer.parseInt(octet);
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Invalid IPv4 address: " + ipAddress, ex);
            }

            if (value < 0 || value > 255) {
                throw new IllegalArgumentException("Invalid IPv4 address: " + ipAddress);
            }
        }
    }

    private record ProbeResult(DeviceStatus status, VendorType vendor) {
    }
}
