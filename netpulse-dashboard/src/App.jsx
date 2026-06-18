import { useCallback, useEffect, useState } from 'react';
import { Activity, Globe } from 'lucide-react';
import ErrorBoundary from './components/ErrorBoundary';
import SubnetScanner from './components/SubnetScanner';
import BulkProvisioning from './components/BulkProvisioning';
import NetworkInventory from './components/NetworkInventory';
import LogTerminal from './components/LogTerminal';
import { useLiveEvents } from './hooks/useLiveEvents';

function App() {
  const [devices, setDevices] = useState([]);
  const [selectedIds, setSelectedIds] = useState(new Set());
  const [loadingDevices, setLoadingDevices] = useState(false);

  const loadElements = useCallback(async () => {
    setLoadingDevices(true);
    try {
      const response = await fetch('/api/v1/discovery/elements');
      if (!response.ok) {
        throw new Error(`HTTP ${response.status}`);
      }
      const data = await response.json();
      setDevices(data);
      setSelectedIds((prev) => {
        const activeIds = new Set(
          data.filter((d) => d.status === 'ACTIVE').map((d) => d.id),
        );
        return new Set([...prev].filter((id) => activeIds.has(id)));
      });
    } catch (error) {
      console.error('Failed to load elements', error);
    } finally {
      setLoadingDevices(false);
    }
  }, []);

  const handleStreamEvent = useCallback(
    (category) => {
      if (category === 'ne-status' || category === 'metrics' || category === 'saga-success' || category === 'saga-failure') {
        loadElements();
      }
    },
    [loadElements],
  );

  const { logs, connected, addLog, clearLogs } = useLiveEvents({
    onEvent: handleStreamEvent,
  });

  useEffect(() => {
    loadElements();
    const interval = setInterval(loadElements, 30000);
    return () => clearInterval(interval);
  }, [loadElements]);

  const handleToggleSelect = (id) => {
    setSelectedIds((prev) => {
      const next = new Set(prev);
      if (next.has(id)) {
        next.delete(id);
      } else {
        next.add(id);
      }
      return next;
    });
  };

  const handleToggleFailure = async (elementId, inject) => {
    try {
      const response = await fetch(
        `/api/v1/simulator/inject-failure?elementId=${elementId}&inject=${inject}`,
        { method: 'POST' },
      );
      if (!response.ok) {
        throw new Error(`HTTP ${response.status}`);
      }
      addLog('system', `Failure injection for device ${elementId} set to: ${inject}`);
    } catch (error) {
      addLog('system', `Failed to inject failure: ${error.message}`);
    }
  };

  const handleScanComplete = () => {
    setTimeout(loadElements, 1500);
  };

  return (
    <ErrorBoundary>
      <div className="dashboard-container">
        <header>
        <h1>
          <Globe size={28} />
          NetPulse NMS Core
        </h1>
        <div className="system-status">
          <span className={`status-dot${connected ? '' : ' disconnected'}`} />
          <Activity size={14} />
          {connected ? 'Live Event Stream Connected' : 'Reconnecting to Event Stream...'}
        </div>
      </header>

      <main>
        <aside className="sidebar">
          <SubnetScanner onLog={addLog} onScanComplete={handleScanComplete} />
          <BulkProvisioning
            selectedIds={selectedIds}
            onLog={addLog}
            onSagaStarted={() => loadElements()}
          />
        </aside>

        <section className="content-area">
          <NetworkInventory
            devices={devices}
            loading={loadingDevices}
            selectedIds={selectedIds}
            onToggleSelect={handleToggleSelect}
            onToggleFailure={handleToggleFailure}
            onRefresh={loadElements}
          />
        </section>
      </main>

        <LogTerminal logs={logs} connected={connected} onClear={clearLogs} />
      </div>
    </ErrorBoundary>
  );
}

export default App;
