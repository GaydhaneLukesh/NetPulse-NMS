package com.netpulse.nms.service;

import com.netpulse.nms.exception.SubnetException;
import com.netpulse.nms.subnet.SubnetAddressGenerator;
import org.springframework.stereotype.Service;

import java.util.List;

//  Optional service layer for exposing subnet IP generation

@Service
public class SubnetService {

    private final List<SubnetAddressGenerator> generators;

    public SubnetService(List<SubnetAddressGenerator> generators) {
        this.generators = generators;
    }

    public List<String> getUsableIps(String subnet) {
        return generators.stream()
                .filter(generator -> generator.supports(subnet))
                .findFirst()
                .orElseThrow(() -> SubnetException.unsupportedIpVersion(subnet))
                .generateIps(subnet);
    }
}
