package com.netpulse.nms.subnet;

import java.util.List;

public interface SubnetAddressGenerator {

    boolean supports(String subnet);

    List<String> generateIps(String subnet);
}
