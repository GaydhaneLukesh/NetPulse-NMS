package com.netpulse.nms.service;

import com.netpulse.nms.enums.DeviceStatus;
import com.netpulse.nms.enums.VendorType;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Component
public class NetworkDiscoverySimulator {

    @Value("${netpulse.discovery.simulator.enabled:true}")
    private boolean enabled;

    @Value("${netpulse.discovery.simulator.active-probability:0.70}")
    private double activeProbability;

    @Value("${netpulse.discovery.simulator.vendor-weights:CISCO=40,JUNIPER=30}")
    private String vendorWeightsConfig;

    @Value("${netpulse.discovery.simulator.default-vendor:CISCO}")
    private String defaultVendorName;

    private final List<WeightedVendor> weightedVendors = new ArrayList<>();
    private VendorType fallbackVendor;

    @PostConstruct
    void init() {
        validateProbability();
        initFallbackVendor();
        initVendorWeights();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public VendorType getFallbackVendor() {
        return fallbackVendor;
    }

    public SimulatedProbe simulateProbe(String ipAddress) {
        DeviceStatus status = simulateStatus();
        VendorType vendor = simulateVendor();
        return new SimulatedProbe(status, vendor);
    }

    public DeviceStatus simulateStatus() {
        return ThreadLocalRandom.current().nextDouble() < activeProbability
                ? DeviceStatus.ACTIVE
                : DeviceStatus.UNREACHABLE;
    }

    public VendorType simulateVendor() {
        if (weightedVendors.isEmpty()) {
            return fallbackVendor;
        }

        int totalWeight = weightedVendors.stream().mapToInt(WeightedVendor::weight).sum();
        int pick = ThreadLocalRandom.current().nextInt(totalWeight);

        int cumulative = 0;
        for (WeightedVendor weightedVendor : weightedVendors) {
            cumulative += weightedVendor.weight();
            if (pick < cumulative) {
                return weightedVendor.vendor();
            }
        }

        return fallbackVendor;
    }

    private void validateProbability() {
        if (activeProbability < 0.0 || activeProbability > 1.0) {
            throw new IllegalArgumentException(
                    "netpulse.discovery.simulator.active-probability must be between 0.0 and 1.0"
            );
        }
    }

    private void initFallbackVendor() {
        try {
            fallbackVendor = VendorType.valueOf(defaultVendorName.trim().toUpperCase());
        } catch (Exception ex) {
            log.warn("Invalid default vendor '{}', falling back to first available enum constant", defaultVendorName, ex);
            fallbackVendor = VendorType.values()[0];
        }
    }

    private void initVendorWeights() {
        weightedVendors.clear();

        for (String entry : vendorWeightsConfig.split(",")) {
            String[] parts = entry.trim().split("=");
            if (parts.length != 2) {
                log.warn("Ignoring malformed vendor weight entry '{}'", entry);
                continue;
            }

            try {
                VendorType vendor = VendorType.valueOf(parts[0].trim().toUpperCase());
                int weight = Integer.parseInt(parts[1].trim());

                if (weight > 0) {
                    weightedVendors.add(new WeightedVendor(vendor, weight));
                }
            } catch (Exception ex) {
                log.warn("Ignoring invalid vendor weight entry '{}'", entry, ex);
            }
        }

        if (weightedVendors.isEmpty()) {
            log.warn("No valid vendor weights configured. Falling back to default vendor {}", fallbackVendor);
        }
    }

    public record SimulatedProbe(DeviceStatus status, VendorType vendor) {
    }

    private record WeightedVendor(VendorType vendor, int weight) {
    }
}