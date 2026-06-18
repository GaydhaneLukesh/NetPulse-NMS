import { useCallback, useEffect, useRef, useState } from 'react';

const MAX_LOGS = 500;

function parseLogEvent(rawData) {
  const match = rawData.match(/^\[(.*?)\] (.*)$/);
  if (match) {
    return { category: match[1].toLowerCase(), message: match[2] };
  }
  return { category: 'system', message: rawData };
}

function safeJsonParse(value) {
  try {
    return JSON.parse(value);
  } catch (error) {
    return null;
  }
}

function normalizeSagaLog(message) {
  const prefixes = [
    { prefix: 'Command event: ', kind: 'command' },
    { prefix: 'Acknowledgment event: ', kind: 'ack' },
    { prefix: 'Rollback event: ', kind: 'rollback' },
  ];

  for (const { prefix, kind } of prefixes) {
    if (!message.startsWith(prefix)) {
      continue;
    }

    const payload = safeJsonParse(message.slice(prefix.length));

    if (kind === 'command' && payload) {
      return {
        category: 'saga',
        message: `Dispatching ${payload.commandType || 'CONFIG'} command for element ${payload.elementId} (saga ${payload.sagaId}).`,
      };
    }

    if (kind === 'ack' && payload) {
      return {
        category: payload.success ? 'saga-success' : 'saga-failure',
        message: payload.success
          ? `Success: configuration applied on element ${payload.elementId} for saga ${payload.sagaId}.`
          : `Failure: configuration rejected on element ${payload.elementId} for saga ${payload.sagaId}${payload.errorMessage ? ` - ${payload.errorMessage}` : ''}.`,
      };
    }

    if (kind === 'rollback' && payload) {
      return {
        category: 'saga',
        message: `Rollback dispatched for element ${payload.elementId} (saga ${payload.sagaId}).`,
      };
    }

    return { category: 'saga', message };
  }

  return { category: 'saga', message };
}

export function useLiveEvents({ onEvent } = {}) {
  const [logs, setLogs] = useState([
    { id: crypto.randomUUID(), time: new Date(), category: 'system', message: 'Initializing console listener...' },
  ]);
  const [connected, setConnected] = useState(false);
  const onEventRef = useRef(onEvent);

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
    const eventSource = new EventSource('/api/v1/streams/events');

    eventSource.addEventListener('connected', (event) => {
      setConnected(true);
      addLog('system', event.data);
    });

    eventSource.addEventListener('log', (event) => {
      const { category, message } = parseLogEvent(event.data);
      const normalized = category === 'saga' ? normalizeSagaLog(message) : { category, message };
      addLog(normalized.category, normalized.message);
      onEventRef.current?.(normalized.category, normalized.message);
    });

    eventSource.onerror = () => {
      setConnected(false);
      addLog('system', 'Connection to SSE stream interrupted. Reconnecting...');
    };

    return () => {
      eventSource.close();
      setConnected(false);
    };
  }, [addLog]);

  return { logs, connected, addLog, clearLogs };
}
