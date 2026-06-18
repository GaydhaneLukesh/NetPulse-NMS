import { useEffect, useRef } from 'react';

function formatTime(date) {
  return date.toLocaleTimeString();
}

export default function LogTerminal({ logs, connected, onClear }) {
  const streamRef = useRef(null);

  useEffect(() => {
    if (streamRef.current) {
      streamRef.current.scrollTop = streamRef.current.scrollHeight;
    }
  }, [logs]);

  return (
    <div className="glass-panel terminal-panel">
      <div className="terminal-header">
        <span>
          LIVE EVENT STREAM TERMINAL (SSE HUB)
          {connected ? ' - Connected' : ' - Reconnecting'}
        </span>
        <button
          type="button"
          onClick={onClear}
          style={{
            cursor: 'pointer',
            color: 'var(--color-danger)',
            background: 'none',
            border: 'none',
            fontSize: '12px',
          }}
        >
          Clear Console
        </button>
      </div>

      <div className="terminal-stream" ref={streamRef}>
        {logs.length === 0 ? (
          <div className="log-entry">
            <span className="log-time">[System]</span> Console cleared.
          </div>
        ) : (
          logs.map((log) => (
            <div key={log.id} className="log-entry">
              <span className="log-time">[{formatTime(log.time)}]</span>
              <span className={`log-tag ${log.category}`}>
                [{log.category.toUpperCase().replace(/-/g, ' ')}]
              </span>
              {log.message}
            </div>
          ))
        )}
      </div>
    </div>
  );
}
