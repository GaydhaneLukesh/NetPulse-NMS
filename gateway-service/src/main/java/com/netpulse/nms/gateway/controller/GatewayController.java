package com.netpulse.nms.gateway.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

@RestController
@CrossOrigin(origins = "*")
public class GatewayController {

    private final RestTemplate restTemplate = new RestTemplate();

    @RequestMapping(value = "/api/v1/discovery/**", method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<?> proxyDiscovery(HttpServletRequest request, @RequestBody(required = false) Object body) {
        String path = request.getRequestURI();
        String query = request.getQueryString() != null ? "?" + request.getQueryString() : "";
        String targetUrl = "http://localhost:8081" + path + query;
        return executeRequest(targetUrl, request.getMethod(), body);
    }

    @RequestMapping(value = "/api/v1/config/**", method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<?> proxyConfig(HttpServletRequest request, @RequestBody(required = false) Object body) {
        String path = request.getRequestURI();
        String query = request.getQueryString() != null ? "?" + request.getQueryString() : "";
        String targetUrl = "http://localhost:8082" + path + query;
        return executeRequest(targetUrl, request.getMethod(), body);
    }

    @RequestMapping(value = "/api/v1/simulator/**", method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<?> proxySimulator(HttpServletRequest request, @RequestBody(required = false) Object body) {
        String path = request.getRequestURI();
        String query = request.getQueryString() != null ? "?" + request.getQueryString() : "";
        String targetUrl = "http://localhost:8083" + path + query;
        return executeRequest(targetUrl, request.getMethod(), body);
    }

    private ResponseEntity<?> executeRequest(String targetUrl, String method, Object body) {
        HttpHeaders headers = new HttpHeaders();
        HttpEntity<?> entity = new HttpEntity<>(body, headers);

        try {
            ResponseEntity<String> response = restTemplate.exchange(
                    targetUrl,
                    HttpMethod.valueOf(method),
                    entity,
                    String.class
            );

            return ResponseEntity.status(response.getStatusCode())
                    .headers(response.getHeaders())
                    .body(response.getBody());

        } catch (Exception ex) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of(
                            "error", "Gateway Routing Error",
                            "message", ex.getMessage()
                    ));
        }
    }
}
