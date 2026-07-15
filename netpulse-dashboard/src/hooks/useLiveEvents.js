import { useCallback, useEffect, useRef, useState } from 'react';
import { DISCOVERY_SERVICE_URL } from '../config/serviceUrls';

const MAX_LOGS = 500;

function parseLogEvent(rawData) {
  const match = rawData.match(/^\[(.*?)\] (.*)$/);
  if (match) {
    return { category: match[1].toLowerCase(), message: match[2] };
  }
  return { category: 'system', message: rawData };
}

function normalizeSagaLog(message) {
  if (message.startsWith('Command event: saga=')) {
    const parts = Object.fromEntries(
      message
        .slice('Command event: '.length)
        .split(', ')
        .map((pair) => pair.split('='))
        .filter(([key, value]) => key && value),
    );
    return {
      category: 'saga',
      message: `Dispatching ${parts.command || 'CONFIG'} command for element ${parts.element} (saga ${parts.saga}).`,
    };
  }

  if (message.startsWith('SUCCESS:') || message.startsWith('FAILURE:')) {
    const isSuccess = message.startsWith('SUCCESS:');
    return {
      category: isSuccess ? 'saga-success' : 'saga-failure',
      message,
    };
  }

  if (message.startsWith('Rollback event: saga=')) {
    const parts = Object.fromEntries(
      message
        .slice('Rollback event: '.length)
        .split(', ')
        .map((pair) => pair.split('='))
        .filter(([key, value]) => key && value),
    );
    return {
      category: 'saga',
      message: `Rollback dispatched for element ${parts.element} (saga ${parts.saga}).`,
    };
  }

  return { category: 'saga', message };
}

function normalizeNeStatusLog(message) {
  if (message.startsWith('Status change: ')) {
    try {
      const payloadStr = message.slice('Status change: '.length);
      const updatedElement = JSON.parse(payloadStr);
      return {
        category: 'ne-status',
        message: `Device ${updatedElement.ipAddress} state transitioned to ${updatedElement.status}`,
      };
    } catch (e) {
      // fallback
    }
  }
  return { category: 'ne-status', message };
}

function normalizeMetricsLog(message) {
  if (message.startsWith('Metrics update: ')) {
    try {
      const payloadStr = message.slice('Metrics update: '.length);
      const updatedElement = JSON.parse(payloadStr);
      return {
        category: 'metrics',
        message: `Metrics polled for ${updatedElement.name} (${updatedElement.ipAddress}): CPU ${updatedElement.cpuUsage}% | Mem ${updatedElement.memoryUsage}%`,
      };
    } catch (e) {
      // fallback
    }
  }
  return { category: 'metrics', message };
}

export function useLiveEvents({ onEvent } = {}) {
  const [logs, setLogs] = useState([
    { id: crypto.randomUUID(), time: new Date(), category: 'system', message: 'Initializing console ledger...' },
  ]);
  const [connected, setConnected] = useState(false);
  const onEventRef = useRef(onEvent);
  const reconnectNotifiedRef = useRef(false);
  const hasConnectedOnceRef = useRef(false);

  useEffect(() => {
    onEventRef.current = onEvent;
  }, [onEvent]);

  const addLog = useCallback((category, message) => {
    setLogs((prev) => {
      const next = [
        ...prev,
        { id: crypto.randomUUID(), time: new Date(), category, message },
      ];
      return next.length > MAX_LOGS ? next.slice(-MAX_LOGS) : next;
    });
  }, []);

  const clearLogs = useCallback(() => {
    setLogs([]);
  }, []);

  useEffect(() => {
    const eventSource = new EventSource(`${DISCOVERY_SERVICE_URL}/api/v1/discovery/events`);

    eventSource.addEventListener('connected', (event) => {
      setConnected(true);
      reconnectNotifiedRef.current = false;

      if (!hasConnectedOnceRef.current) {
        hasConnectedOnceRef.current = true;
        addLog('system', event.data);
      } else {
        addLog('system', 'Reconnected to NetPulse event stream.');
      }
    });

    eventSource.addEventListener('log', (event) => {
      const { category, message } = parseLogEvent(event.data);
      let normalized;
      if (category === 'saga') {
        normalized = normalizeSagaLog(message);
      } else if (category === 'ne-status') {
        normalized = normalizeNeStatusLog(message);
      } else if (category === 'metrics') {
        normalized = normalizeMetricsLog(message);
      } else {
        normalized = { category, message };
      }
      addLog(normalized.category, normalized.message);
      onEventRef.current?.(category, message);
    });

    eventSource.onerror = () => {
      setConnected(false);
      if (!reconnectNotifiedRef.current) {
        reconnectNotifiedRef.current = true;
        addLog('system', 'Connection to SSE stream interrupted. Reconnecting...');
      }
    };

    return () => {
      eventSource.close();
      setConnected(false);
    };
  }, [addLog]);

  return { logs, connected, addLog, clearLogs };
}
