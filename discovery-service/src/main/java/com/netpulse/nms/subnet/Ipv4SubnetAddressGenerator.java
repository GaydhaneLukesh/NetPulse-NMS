package com.netpulse.nms.subnet;

import com.netpulse.nms.exception.SubnetException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class Ipv4SubnetAddressGenerator implements SubnetAddressGenerator {

    private record CidrParts(String ipAddress, int prefixLength) {
    }

    @Override
    public boolean supports(String subnet) {
        return subnet != null && subnet.contains(".") && subnet.contains("/");
    }

    @Override
    public List<String> generateIps(String subnet) {

        CidrParts cidrParts = parseCidr(subnet);

        long baseAddress = ipv4ToLong(cidrParts.ipAddress());
        long mask = cidrParts.prefixLength() == 0
                ? 0
                : (0xFFFFFFFFL << (32 - cidrParts.prefixLength())) & 0xFFFFFFFFL;
        long networkAddress = baseAddress & mask;
        long addressCount = 1L << (32 - cidrParts.prefixLength());

        List<String> ips = new ArrayList<>();

        long firstHostOffset = addressCount > 2 ? 1 : 0;
        long lastHostOffset = addressCount > 2 ? addressCount - 2 : addressCount - 1;

        for (long i = firstHostOffset; i <= lastHostOffset; i++) {
            ips.add(longToIpv4(networkAddress + i));
        }

        return ips;
    }

    private CidrParts parseCidr(String subnet) {

        if (subnet == null) {
            throw SubnetException.invalidCidrFormat("null");
        }

        String[] parts = subnet.split("/");

        if (parts.length != 2) {
            throw SubnetException.invalidCidrFormat(subnet);
        }

        int prefixLength;
        try {
            prefixLength = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            throw SubnetException.invalidPrefixLength(parts[1]);
        }

        if (prefixLength < 0 || prefixLength > 32) {
            throw SubnetException.invalidPrefixLength(String.valueOf(prefixLength));
        }

        return new CidrParts(parts[0], prefixLength);
    }

    private long ipv4ToLong(String ipAddress) {

        String[] octets = ipAddress.split("\\.");

        if (octets.length != 4) {
            throw SubnetException.invalidIpFormat(ipAddress);
        }

        long result = 0;

        for (String octet : octets) {

            int value;
            try {
                value = Integer.parseInt(octet);
            } catch (NumberFormatException e) {
                throw SubnetException.invalidOctetRange(octet);
            }

            if (value < 0 || value > 255) {
                throw SubnetException.invalidOctetRange(octet);
            }

            result = (result << 8) | value;
        }

        return result;
    }

    private String longToIpv4(long address) {
        return String.format(
                "%d.%d.%d.%d",
                (address >> 24) & 255,
                (address >> 16) & 255,
                (address >> 8) & 255,
                address & 255
        );
    }
}
