package com.netpulse.nms.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SubnetUtilityTest {

    @Test
    void generateIpsReturnsUsableHostAddressesInCidrRange() {

        List<String> ips = SubnetUtility.generateIps("192.168.1.0/29");

        assertThat(ips)
                .containsExactly(
                        "192.168.1.1",
                        "192.168.1.2",
                        "192.168.1.3",
                        "192.168.1.4",
                        "192.168.1.5",
                        "192.168.1.6"
                );
    }
}
