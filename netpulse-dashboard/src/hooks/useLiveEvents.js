import { useCallback, useEffect, useRef, useState } from 'react';

const MAX_LOGS = 500;

function parseLogEvent(rawData) {
  const match = rawData.match(/^\[(.*?)\] (.*)$/);
  if (match) {
    return { category: match[1].toLowerCase(), message: match[2] };
  }
  return { category: 'system', message: rawData };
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
      addLog(category, message);
      onEventRef.current?.(category, message);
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
