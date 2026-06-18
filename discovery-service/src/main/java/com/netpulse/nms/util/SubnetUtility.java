package com.netpulse.nms.util;

import com.netpulse.nms.subnet.Ipv4SubnetAddressGenerator;
import com.netpulse.nms.subnet.SubnetAddressGenerator;

import java.util.List;

public final class SubnetUtility {

    private static final SubnetAddressGenerator IPV4_GENERATOR = new Ipv4SubnetAddressGenerator();

    private SubnetUtility() {
    }

    public static List<String> generateIps(String subnet) {
        return IPV4_GENERATOR.generateIps(subnet);
    }
}
