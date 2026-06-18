package com.netpulse.nms.controller;

import com.netpulse.nms.service.SubnetService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

//    REST endpoint: GET /api/v1/discovery/subnets/usable-ips?cidr=192.168.1.0/24

@RestController
@RequestMapping("/api/v1/discovery")
public class SubnetController {

    private final SubnetService subnetService;

    public SubnetController(SubnetService subnetService) {
        this.subnetService = subnetService;
    }

    @GetMapping("/subnets/usable-ips")
    public List<String> getUsableIps(@RequestParam String cidr) {
        return subnetService.getUsableIps(cidr);
    }
}
