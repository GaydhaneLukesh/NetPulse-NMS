package com.netpulse.nms.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.netpulse.nms.entity.NetworkElement;
import com.netpulse.nms.enums.DeviceStatus;
import com.netpulse.nms.enums.VendorType;
import com.netpulse.nms.repository.NetworkElementRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ScheduledMetricsPollerTest {

    @Test
    void pollActiveElementsAcquiresLockAndUpdatesMetrics() throws Exception {
        RedissonClient redissonClient = mock(RedissonClient.class);
        NetworkElementRepository repository = mock(NetworkElementRepository.class);
        SseEmittersService sseEmittersService = mock(SseEmittersService.class);
        ObjectMapper objectMapper = mock(ObjectMapper.class);

        NetworkElement ne = NetworkElement.builder()
                .id(UUID.randomUUID())
                .name("Device-192.168.1.2")
                .ipAddress("192.168.1.2")
                .status(DeviceStatus.ACTIVE)
                .vendor(VendorType.CISCO)
                .build();

        when(repository.findAllByStatus(DeviceStatus.ACTIVE)).thenReturn(List.of(ne));

        RLock lock = mock(RLock.class);
        when(redissonClient.getLock("lock:device:" + ne.getId())).thenReturn(lock);
        when(lock.tryLock(eq(0L), eq(10L), eq(TimeUnit.SECONDS))).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
        when(objectMapper.writeValueAsString(any())).thenReturn("{}");

        ScheduledMetricsPoller poller = new ScheduledMetricsPoller(redissonClient, repository, sseEmittersService, objectMapper);
        poller.pollActiveElements();

        verify(lock).tryLock(0, 10, TimeUnit.SECONDS);
        verify(repository).save(ne);
        verify(sseEmittersService).broadcast(eq("metrics"), anyString());
        verify(lock).unlock();

        assertThat(ne.getCpuUsage()).isBetween(10, 100);
        assertThat(ne.getMemoryUsage()).isBetween(10, 100);
        assertThat(ne.getLastPolledAt()).isNotNull();
    }

    @Test
    void pollActiveElementsSkipsWhenLockIsHeld() throws Exception {
        RedissonClient redissonClient = mock(RedissonClient.class);
        NetworkElementRepository repository = mock(NetworkElementRepository.class);
        SseEmittersService sseEmittersService = mock(SseEmittersService.class);
        ObjectMapper objectMapper = mock(ObjectMapper.class);

        NetworkElement ne = NetworkElement.builder()
                .id(UUID.randomUUID())
                .name("Device-192.168.1.2")
                .ipAddress("192.168.1.2")
                .status(DeviceStatus.ACTIVE)
                .vendor(VendorType.CISCO)
                .build();

        when(repository.findAllByStatus(DeviceStatus.ACTIVE)).thenReturn(List.of(ne));

        RLock lock = mock(RLock.class);
        when(redissonClient.getLock("lock:device:" + ne.getId())).thenReturn(lock);
        when(lock.tryLock(eq(0L), eq(10L), eq(TimeUnit.SECONDS))).thenReturn(false);

        ScheduledMetricsPoller poller = new ScheduledMetricsPoller(redissonClient, repository, sseEmittersService, objectMapper);
        poller.pollActiveElements();

        verify(lock).tryLock(0, 10, TimeUnit.SECONDS);
        verify(repository, never()).save(any(NetworkElement.class));
        verify(sseEmittersService, never()).broadcast(anyString(), anyString());
        verify(lock, never()).unlock();
    }
}
