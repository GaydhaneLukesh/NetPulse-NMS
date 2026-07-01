import React, { useEffect, useRef, useState } from 'react';
import { ClipboardList, Download, FileText, Zap } from 'lucide-react';
import { syncFailureInjectionForElements } from '../api/simulatorApi';
import { CONFIG_SERVICE_URL } from '../config/serviceUrls';

const DEFAULT_CONFIG = JSON.stringify(
  {
    hostname: 'edge-router-01',
    interface: 'ge-0/0/0',
    description: 'Uplink to core',
  },
  null,
  2,
);

const DEFAULT_ROLLBACK = JSON.stringify(
  {
    rollback: 'restore previous interface settings',
    action: 'revert',
  },
  null,
  2,
);

export default function BulkProvisioning({
  selectedIds,
  failureInjectedIds,
  devices,
  onLog,
  onSagaFinished,
}) {
  const [newConfig, setNewConfig] = useState(() => {
    return localStorage.getItem('netpulse_lastNewConfig') || DEFAULT_CONFIG;
  });

  const [rollbackConfig, setRollbackConfig] = useState(() => {
    return localStorage.getItem('netpulse_lastRollbackConfig') || DEFAULT_ROLLBACK;
  });

  const [loading, setLoading] = useState(false);
  const sagaPollRef = useRef(null);
  const activeSagaIdRef = useRef(null);
  const applyingLoggedRef = useRef(false);

  const handleNewConfigChange = (e) => {
    const value = e.target.value;
    setNewConfig(value);
    localStorage.setItem('netpulse_lastNewConfig', value);
  };

  const handleRollbackConfigChange = (e) => {
    const value = e.target.value;
    setRollbackConfig(value);
    localStorage.setItem('netpulse_lastRollbackConfig', value);
  };

  const resolveDeviceLabel = (elementId) => {
    const device = devices.find((d) => d.id === elementId);
    return device?.ipAddress || elementId;
  };

  const handlePush = async () => {
    const elementIds = Array.from(selectedIds);

    if (elementIds.length === 0) {
      window.alert('Please select at least one ACTIVE device to apply configuration.');
      return;
    }

    const injectedSelected = elementIds.filter((id) => failureInjectedIds.has(id));

    setLoading(true);
    stopSagaPolling();

    try {
      onLog('system', `Initiating Bulk Config Saga on ${elementIds.length} selected element(s)...`);
      onLog('system', 'Syncing failure injection state with southbound simulator (8083)...');

      await syncFailureInjectionForElements(elementIds, failureInjectedIds);

      elementIds.forEach((elementId) => {
        const inject = failureInjectedIds.has(elementId);
        onLog(
          inject ? 'saga-failure' : 'saga-success',
          inject
            ? `Simulator armed to REJECT ${resolveDeviceLabel(elementId)} (element ${elementId}).`
            : `Simulator armed to ACCEPT ${resolveDeviceLabel(elementId)} (element ${elementId}).`,
        );
      });

      if (injectedSelected.length > 0) {
        onLog(
          'saga-failure',
          `Failure injection is active on ${injectedSelected.length} selected element(s). Expect SAGA FAILURE and rollback in the live stream.`,
        );
      } else {
        onLog(
          'saga-success',
          'No failure injection is active. Expect SAGA SUCCESS acknowledgements in the live stream.',
        );
      }

      const response = await fetch(`${CONFIG_SERVICE_URL}/api/v1/config/push`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          elementIds,
          newConfig,
          rollbackConfig,
        }),
      });

      if (!response.ok) {
        throw new Error(`HTTP ${response.status}`);
      }

      const data = await response.json();
      onLog('system', `Saga orchestrated. Saga ID: ${data.sagaId}. Status: ${data.status}.`);
      startSagaPolling(data.sagaId, injectedSelected.length > 0);
    } catch (error) {
      onLog('scan-failure', `Saga trigger failed: ${error.message}`);
    } finally {
      setLoading(false);
    }
  };

  const stopSagaPolling = () => {
    if (sagaPollRef.current) {
      clearInterval(sagaPollRef.current);
      sagaPollRef.current = null;
    }
    applyingLoggedRef.current = false;
  };

  const logFinalSagaOutcome = (saga, expectsFailure) => {
    if (!saga) {
      return;
    }

    if (saga.status === 'APPLIED') {
      if (expectsFailure) {
        onLog(
          'saga-failure',
          `Saga ${saga.id} completed with SUCCESS even though failure injection was enabled. Restart saga-orchestrator (8082) with the latest code and try again.`,
        );
      } else {
        onLog('saga-success', `Saga ${saga.id} completed successfully on all selected elements.`);
      }
      return;
    }

    if (saga.status === 'ROLLED_BACK') {
      onLog(
        'saga-failure',
        expectsFailure
          ? `Saga ${saga.id} rolled back as expected after injected failure.`
          : `Saga ${saga.id} rolled back after a rejected step.`,
      );
      return;
    }

    if (saga.status === 'ROLLED_BACK_FAILED') {
      onLog('saga-failure', `Saga ${saga.id} rollback failed.`);
      return;
    }

    if (saga.status === 'ROLLBACK_INITIATED') {
      onLog('saga-failure', `Saga ${saga.id} entered rollback.`);
    }
  };

  const fetchSagaStatus = async (sagaId) => {
    const response = await fetch(`${CONFIG_SERVICE_URL}/api/v1/config/sagas`);
    if (!response.ok) {
      throw new Error(`HTTP ${response.status}`);
    }

    const sagas = await response.json();
    return sagas.find((saga) => saga.id === sagaId) || null;
  };

  const startSagaPolling = (sagaId, expectsFailure) => {
    activeSagaIdRef.current = sagaId;
    applyingLoggedRef.current = false;

    const poll = async () => {
      try {
        const saga = await fetchSagaStatus(sagaId);
        if (!saga || activeSagaIdRef.current !== sagaId) {
          return;
        }

        if (saga.status === 'APPLYING' || saga.status === 'ROLLBACK_INITIATED') {
          if (!applyingLoggedRef.current) {
            applyingLoggedRef.current = true;
            onLog('saga', `Saga ${sagaId} is running. Watch the live stream for per-element acknowledgements.`);
          }
          return;
        }

        stopSagaPolling();
        logFinalSagaOutcome(saga, expectsFailure);
        onSagaFinished?.(saga);
      } catch (error) {
        onLog('scan-failure', `Failed to check saga ${sagaId} status: ${error.message}`);
      }
    };

    poll();
    sagaPollRef.current = setInterval(poll, 1500);
  };

  useEffect(() => () => stopSagaPolling(), []);

  const loadExampleConfig = () => {
    setNewConfig(DEFAULT_CONFIG);
    localStorage.setItem('netpulse_lastNewConfig', DEFAULT_CONFIG);
    onLog('system', 'Loaded a sample config payload into the editor.');
  };

  const loadRollbackExample = () => {
    setRollbackConfig(DEFAULT_ROLLBACK);
    localStorage.setItem('netpulse_lastRollbackConfig', DEFAULT_ROLLBACK);
    onLog('system', 'Loaded a sample rollback payload into the editor.');
  };

  const copyPayloadSummary = async () => {
    const summary = [
      `Selected devices: ${selectedIds.size}`,
      `Failure injected: ${[...selectedIds].filter((id) => failureInjectedIds.has(id)).length}`,
      `New config chars: ${newConfig.length}`,
      `Rollback chars: ${rollbackConfig.length}`,
    ].join('\n');

    try {
      await navigator.clipboard.writeText(summary);
      onLog('system', 'Copied payload summary to clipboard.');
    } catch (error) {
      onLog('system', `Clipboard copy failed: ${error.message}`);
    }
  };

  return (
    <div className="glass-panel">
      <div className="panel-title">
        <span>Bulk Saga Provisioning</span>
        <span style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
          {selectedIds.size} selected
        </span>
      </div>

      <div className="form-group">
        <label htmlFor="newConfigText">New Config Payload (JSON/Text)</label>
        <textarea
          id="newConfigText"
          value={newConfig}
          onChange={handleNewConfigChange}
          placeholder="Enter configuration payload (JSON or text)"
        />
      </div>

      <div className="form-group">
        <label htmlFor="rollbackConfigText">Compensating Rollback Config</label>
        <textarea
          id="rollbackConfigText"
          value={rollbackConfig}
          onChange={handleRollbackConfigChange}
          placeholder="Enter compensating rollback configuration"
        />
      </div>

      <button
        type="button"
        className="btn"
        onClick={handlePush}
        disabled={loading || selectedIds.size === 0}
      >
        <Zap size={16} />
        {loading ? 'Dispatching Saga...' : 'Push Config Saga'}
      </button>

      <div className="quick-actions-row" aria-label="Saga quick actions">
        <button type="button" className="quick-action-chip" onClick={loadExampleConfig}>
          <FileText size={13} />
          Load sample config
        </button>
        <button type="button" className="quick-action-chip" onClick={loadRollbackExample}>
          <ClipboardList size={13} />
          Load rollback
        </button>
        <button type="button" className="quick-action-chip" onClick={copyPayloadSummary}>
          <Download size={13} />
          Copy summary
        </button>
      </div>
    </div>
  );
}
