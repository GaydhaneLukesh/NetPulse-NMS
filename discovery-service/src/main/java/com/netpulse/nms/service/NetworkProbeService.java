package com.netpulse.nms.service;

import com.netpulse.nms.entity.NetworkElement;
import com.netpulse.nms.enums.DeviceStatus;
import com.netpulse.nms.enums.VendorType;
import com.netpulse.nms.repository.NetworkElementRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.InetAddress;
import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class NetworkProbeService {

    private final NetworkElementRepository repository;

    private final OutboxEventService outboxEventService;

    private final SseEmittersService sseEmittersService;

    @Value("${netpulse.discovery.simulator.enabled:true}")
    private boolean simulatorEnabled;

    @Value("${netpulse.discovery.simulator.active-host-suffixes:2,3}")
    private String activeHostSuffixes;

    public void pingAndRegister(String ipAddress) {

        try {

            DeviceStatus status = isReachable(ipAddress)
                    ? DeviceStatus.ACTIVE
                    : DeviceStatus.UNREACHABLE;

            saveNetworkElement(ipAddress, status);

        } catch (Exception ex) {

            log.warn("Unable to connect to IP: {}", ipAddress, ex);
            saveNetworkElement(ipAddress, DeviceStatus.UNREACHABLE);
        }
    }

    boolean isReachable(String ipAddress) throws Exception {

        if (simulatorEnabled) {
            return isSimulatedActiveHost(ipAddress);
        }

        InetAddress inetAddress =
                InetAddress.getByName(ipAddress);

        return inetAddress.isReachable(500);
    }

    private void saveNetworkElement(
            String ipAddress,
            DeviceStatus status
    ) {

        NetworkElement element =
                repository.findByIpAddress(ipAddress)
                        .orElseGet(() ->
                                NetworkElement.builder()
                                        .ipAddress(ipAddress)
                                        .createdAt(LocalDateTime.now())
                                        .build()
                        );

        DeviceStatus oldStatus = element.getStatus();

        element.setName("Device-" + ipAddress);
        element.setVendor(resolveVendor(ipAddress));
        element.setStatus(status);
        element.setSoftwareVersion("IOS-XE");

        if (element.getCreatedAt() == null) {
            element.setCreatedAt(LocalDateTime.now());
        }

        NetworkElement savedElement = repository.save(element);

        log.info(
                "Network element {} saved with status {}",
                ipAddress,
                status
        );

        if (oldStatus != status) {
            String eventType = status == DeviceStatus.ACTIVE
                    ? "NE_DISCOVERED"
                    : "NE_STATUS_CHANGED";

            outboxEventService.recordNetworkElementEvent(savedElement, eventType);
        }

        sseEmittersService.broadcast(
                "ne-status",
                "Network element " + ipAddress + " is " + status
        );
    }

    private VendorType resolveVendor(String ipAddress) {

        return ipAddress.endsWith(".2")
                ? VendorType.JUNIPER
                : VendorType.CISCO;
    }

    private boolean isSimulatedActiveHost(String ipAddress) {

        String suffix =
                ipAddress.substring(ipAddress.lastIndexOf(".") + 1);

        for (String activeHostSuffix : activeHostSuffixes.split(",")) {
            if (suffix.equals(activeHostSuffix.trim())) {
                return true;
            }
        }

        return false;
    }
}
