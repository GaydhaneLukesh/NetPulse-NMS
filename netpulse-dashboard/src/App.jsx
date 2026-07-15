import { useCallback, useEffect, useRef, useState } from 'react';
import { Activity, Globe, Radio } from 'lucide-react';
import ErrorBoundary from './components/ErrorBoundary';
import SubnetScanner from './components/SubnetScanner';
import BulkProvisioning from './components/BulkProvisioning';
import SimulationControls from './components/SimulationControls';
import NetworkInventory from './components/NetworkInventory';
import LogTerminal from './components/LogTerminal';
import { useLiveEvents } from './hooks/useLiveEvents';
import { DISCOVERY_SERVICE_URL } from './config/serviceUrls';
import { setFailureInjection } from './api/simulatorApi';

const LAST_SCAN_STORAGE_KEY = 'netpulse_lastScan';

function readStoredScan() {
  try {
    const stored = localStorage.getItem(LAST_SCAN_STORAGE_KEY);
    return stored ? JSON.parse(stored) : null;
  } catch (error) {
    return null;
  }
}

function App() {
  const [devices, setDevices] = useState([]);
  const [selectedIds, setSelectedIds] = useState(new Set());
  const [failureInjectedIds, setFailureInjectedIds] = useState(new Set());
  const [loadingDevices, setLoadingDevices] = useState(false);
  const [scanContext, setScanContext] = useState(() => readStoredScan());
  const scanPollRef = useRef(null);
  const activeScanRef = useRef(null);
  const syncScanStatusRef = useRef(null);

  const handleLiveEvent = useCallback((category, message) => {
    if (category === 'ne-status' && message.startsWith('Status change: ')) {
      try {
        const payloadStr = message.slice('Status change: '.length);
        const updatedElement = JSON.parse(payloadStr);

        setDevices((prevDevices) =>
          prevDevices.map((device) => {
            if (device.id === updatedElement.id || device.ipAddress === updatedElement.ipAddress) {
              return {
                ...device,
                status: updatedElement.status,
                vendor: updatedElement.vendor || device.vendor,
                softwareVersion: updatedElement.softwareVersion || device.softwareVersion,
                cpuUsage: updatedElement.cpuUsage !== undefined ? updatedElement.cpuUsage : device.cpuUsage,
                memoryUsage: updatedElement.memoryUsage !== undefined ? updatedElement.memoryUsage : device.memoryUsage,
                lastPolledAt: updatedElement.lastPolledAt || device.lastPolledAt,
              };
            }
            return device;
          })
        );
      } catch (error) {
        console.error('Failed to parse ne-status payload', error);
      }
      return;
    }

    if (category === 'metrics' && message.startsWith('Metrics update: ')) {
      try {
        const payloadStr = message.slice('Metrics update: '.length);
        const updatedElement = JSON.parse(payloadStr);

        setDevices((prevDevices) =>
          prevDevices.map((device) => {
            if (device.id === updatedElement.id || device.ipAddress === updatedElement.ipAddress) {
              return {
                ...device,
                cpuUsage: updatedElement.cpuUsage !== undefined ? updatedElement.cpuUsage : device.cpuUsage,
                memoryUsage: updatedElement.memoryUsage !== undefined ? updatedElement.memoryUsage : device.memoryUsage,
                lastPolledAt: updatedElement.lastPolledAt || device.lastPolledAt,
              };
            }
            return device;
          })
        );
      } catch (error) {
        console.error('Failed to parse metrics payload', error);
      }
      return;
    }

    const activeScan = activeScanRef.current;
    if (activeScan && activeScan.status === 'IN_PROGRESS') {
      if (
        category === 'system'
        && message.includes(`Discovery job ${activeScan.jobId}`)
        && (message.includes('completed') || message.includes('failed'))
      ) {
        syncScanStatusRef.current?.(activeScan.jobId, activeScan.subnet);
      }
    }
  }, []);

  const { logs, connected, addLog, clearLogs } = useLiveEvents({ onEvent: handleLiveEvent });

  const clearScanPolling = useCallback(() => {
    if (scanPollRef.current) {
      clearInterval(scanPollRef.current);
      scanPollRef.current = null;
    }
  }, []);

  const persistScanContext = useCallback((nextContext) => {
    setScanContext(nextContext);

    try {
      if (nextContext) {
        localStorage.setItem(LAST_SCAN_STORAGE_KEY, JSON.stringify(nextContext));
      } else {
        localStorage.removeItem(LAST_SCAN_STORAGE_KEY);
      }
    } catch (error) {
      console.warn('Unable to persist scan context', error);
    }
  }, []);

  const loadElementsForJob = useCallback(async (jobId) => {
    if (!jobId) {
      setDevices([]);
      setSelectedIds(new Set());
      setFailureInjectedIds(new Set());
      return [];
    }

    setLoadingDevices(true);
    try {
      const response = await fetch(`${DISCOVERY_SERVICE_URL}/api/v1/discovery/elements/jobs/${jobId}`);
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
      addLog('system', `Inventory loaded: ${data.length} device(s) found for this subnet.`);
      return data;
    } catch (error) {
      addLog('scan-failure', `Failed to load subnet results: ${error.message}`);
      setDevices([]);
      setSelectedIds(new Set());
      return [];
    } finally {
      setLoadingDevices(false);
    }
  }, [addLog]);

  const syncScanStatus = useCallback(
    async (jobId, subnet) => {
      try {
        const response = await fetch(`${DISCOVERY_SERVICE_URL}/api/v1/discovery/jobs/${jobId}`);
        if (!response.ok) {
          throw new Error(`HTTP ${response.status}`);
        }

        const job = await response.json();

        if (job.status === 'IN_PROGRESS') {
          return;
        }

        clearScanPolling();

        if (job.status === 'COMPLETED') {
          addLog('system', `Scan completed for subnet ${subnet}. Refreshing inventory.`);
          persistScanContext({ jobId, subnet, status: 'COMPLETED' });
          await loadElementsForJob(jobId);
          return;
        }

        addLog('scan-failure', `Scan failed for subnet ${subnet}. Inventory was not updated.`);
        persistScanContext({ jobId, subnet, status: 'FAILED' });
        setLoadingDevices(false);
        setDevices([]);
        setSelectedIds(new Set());
      } catch (error) {
        addLog('scan-failure', `Could not check scan status for ${subnet}: ${error.message}`);
      }
    },
    [addLog, clearScanPolling, loadElementsForJob, persistScanContext],
  );

  useEffect(() => {
    syncScanStatusRef.current = syncScanStatus;
  }, [syncScanStatus]);

  useEffect(() => {
    activeScanRef.current = scanContext?.status === 'IN_PROGRESS' ? scanContext : null;
  }, [scanContext]);

  useEffect(() => {
    let cancelled = false;

    const verifyServices = async () => {
      addLog('system', `Checking discovery service at ${DISCOVERY_SERVICE_URL}...`);
      try {
        const response = await fetch(`${DISCOVERY_SERVICE_URL}/api/v1/discovery/elements`, {
          signal: AbortSignal.timeout(5000),
        });
        if (cancelled) {
          return;
        }
        if (response.ok) {
          addLog('system', 'Discovery service is reachable.');
        } else {
          addLog('scan-failure', `Discovery service returned HTTP ${response.status}.`);
        }
      } catch (error) {
        if (!cancelled) {
          addLog(
            'scan-failure',
            `Discovery service unreachable at ${DISCOVERY_SERVICE_URL}: ${error.message}`,
          );
        }
      }
    };

    verifyServices();
    return () => {
      cancelled = true;
    };
  }, [addLog]);

  const startScanPolling = useCallback(
    (jobId, subnet) => {
      clearScanPolling();

      const poll = () => {
        syncScanStatus(jobId, subnet);
      };

      addLog('system', `Watching discovery job ${jobId} until it completes.`);
      poll();
      scanPollRef.current = setInterval(poll, 2000);
    },
    [addLog, clearScanPolling, syncScanStatus],
  );

  useEffect(() => {
    if (!scanContext?.jobId) {
      setDevices([]);
      setSelectedIds(new Set());
      setFailureInjectedIds(new Set());
      return;
    }

    if (scanContext.status === 'IN_PROGRESS') {
      startScanPolling(scanContext.jobId, scanContext.subnet);
      return;
    }

    if (scanContext.status === 'COMPLETED') {
      loadElementsForJob(scanContext.jobId);
    }

    return () => clearScanPolling();
  }, [clearScanPolling, loadElementsForJob, scanContext, startScanPolling]);

  useEffect(() => {
    return () => clearScanPolling();
  }, [clearScanPolling]);

  const handleToggleSelect = (id) => {
    const isSelected = selectedIds.has(id);

    setSelectedIds((prev) => {
      const next = new Set(prev);
      if (next.has(id)) {
        next.delete(id);
      } else {
        next.add(id);
      }
      return next;
    });

    addLog('system', `${isSelected ? 'Removed' : 'Added'} device ${id} ${isSelected ? 'from' : 'to'} the saga selection.`);
  };

  const handleScanQueued = (scanResult) => {
    const nextContext = {
      jobId: scanResult.jobId,
      subnet: scanResult.subnet,
      status: scanResult.status || 'IN_PROGRESS',
    };

    setDevices([]);
    setSelectedIds(new Set());
    setFailureInjectedIds(new Set());
    setLoadingDevices(nextContext.status === 'IN_PROGRESS');
    persistScanContext(nextContext);

    if (nextContext.status === 'IN_PROGRESS') {
      addLog('system', `Discovery job ${nextContext.jobId} started for subnet ${nextContext.subnet}.`);
      startScanPolling(nextContext.jobId, nextContext.subnet);
      return;
    }

    if (nextContext.status === 'COMPLETED') {
      loadElementsForJob(nextContext.jobId);
    }
  };

  const handleToggleFailure = async (elementId, inject) => {
    const device = devices.find((d) => d.id === elementId);
    const deviceLabel = device?.ipAddress || elementId;

    try {
      await setFailureInjection(elementId, inject);

      setFailureInjectedIds((prev) => {
        const next = new Set(prev);
        if (inject) {
          next.add(elementId);
        } else {
          next.delete(elementId);
        }
        return next;
      });

      if (inject) {
        addLog(
          'saga-failure',
          `Failure injection ENABLED for ${deviceLabel}. Simulator will reject the next APPLY_CONFIG for this element.`,
        );
      } else {
        addLog(
          'saga-success',
          `Failure injection DISABLED for ${deviceLabel}. Simulator will accept the next APPLY_CONFIG for this element.`,
        );
      }
    } catch (error) {
      addLog('scan-failure', `Failed to update failure injection for ${deviceLabel}: ${error.message}`);
    }
  };

  const handleRefresh = () => {
    if (scanContext?.jobId) {
      addLog('system', `Refreshing inventory for latest scanned subnet ${scanContext.subnet}.`);
      loadElementsForJob(scanContext.jobId);
    }
  };

  return (
    <ErrorBoundary>
      <div className="dashboard-container">
        <header>
          <div className="header-left">
            <h1>
              <Globe size={26} />
              NetPulse NMS
            </h1>
            <span className="header-subtitle">Distributed Element Management &amp; Configuration Engine</span>
          </div>
          <div className="header-right">
            <span className="mode-badge">Mode: Sandbox Standalone</span>
            <div className={`sse-badge${connected ? '' : ' disconnected'}`}>
              <span className={`status-dot${connected ? '' : ' disconnected'}`} />
              <Radio size={12} />
              {connected ? 'Mock Stream Active' : 'Stream Reconnecting...'}
            </div>
          </div>
        </header>

        <main>
          <aside className="sidebar">
            <SubnetScanner onLog={addLog} onScanComplete={handleScanQueued} />
            <BulkProvisioning
              selectedIds={selectedIds}
              failureInjectedIds={failureInjectedIds}
              devices={devices}
              onLog={addLog}
              onSagaFinished={() => {
                if (scanContext?.jobId) {
                  loadElementsForJob(scanContext.jobId);
                }
              }}
            />
            <SimulationControls
              devices={devices}
              failureInjectedIds={failureInjectedIds}
              onToggleFailure={handleToggleFailure}
            />
          </aside>

          <section className="content-area">
            <NetworkInventory
              devices={devices}
              loading={loadingDevices}
              selectedIds={selectedIds}
              failureInjectedIds={failureInjectedIds}
              onToggleSelect={handleToggleSelect}
              onToggleFailure={handleToggleFailure}
              onRefresh={handleRefresh}
              scanLabel={scanContext?.subnet}
              hasScan={Boolean(scanContext?.jobId)}
              scanStatus={scanContext?.status}
            />
          </section>
        </main>

        <LogTerminal logs={logs} connected={connected} onClear={clearLogs} />
      </div>
    </ErrorBoundary>
  );
}

export default App;
