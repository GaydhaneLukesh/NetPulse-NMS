package com.netpulse.nms.controller;

import com.netpulse.nms.dto.ScanResponseDTO;
import com.netpulse.nms.repository.NetworkElementRepository;
import com.netpulse.nms.service.DiscoveryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DiscoveryController.class)
class DiscoveryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private DiscoveryService discoveryService;

    @MockBean
    private NetworkElementRepository networkElementRepository;

    @Test
    void scanSubnetReturnsAcceptedJobTrackingResponse() throws Exception {

        UUID jobId = UUID.randomUUID();

        when(discoveryService.triggerSubnetScan("192.168.1.0/29"))
                .thenReturn(ScanResponseDTO.builder()
                        .jobId(jobId)
                        .status("IN_PROGRESS")
                        .build());

        mockMvc.perform(post("/api/v1/discovery/scan")
                        .param("subnet", "192.168.1.0/29"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.jobId").value(jobId.toString()))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
    }
}
