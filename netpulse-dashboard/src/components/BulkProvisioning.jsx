import React, { useEffect, useRef, useState } from 'react';
import { ClipboardList, Download, FileText, Zap } from 'lucide-react';

export default function BulkProvisioning({ selectedIds, onLog, onSagaStarted }) {
  const [newConfig, setNewConfig] = useState(() => {
    return localStorage.getItem('netpulse_lastNewConfig') || '';
  });
  
  const [rollbackConfig, setRollbackConfig] = useState(() => {
    return localStorage.getItem('netpulse_lastRollbackConfig') || '';
  });
  
  const [loading, setLoading] = useState(false);
  const sagaPollRef = useRef(null);
  const activeSagaIdRef = useRef(null);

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

  const handlePush = async () => {
    const elementIds = Array.from(selectedIds);

    if (elementIds.length === 0) {
      window.alert('Please select at least one ACTIVE device to apply configuration.');
      return;
    }

    setLoading(true);
    onLog('system', `Initiating Bulk Config Saga on ${elementIds.length} elements...`);
    stopSagaPolling();

    try {
      const response = await fetch('/api/v1/config/push', {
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
      onLog('system', `Saga orchestrated! Status: ${data.status}, Saga ID: ${data.sagaId}`);
      startSagaPolling(data.sagaId);
      onSagaStarted?.(data);
    } catch (error) {
      onLog('system', `Saga trigger failed: ${error.message}`);
    } finally {
      setLoading(false);
    }
  };

  const stopSagaPolling = () => {
    if (sagaPollRef.current) {
      clearInterval(sagaPollRef.current);
      sagaPollRef.current = null;
    }
  };

  const logFinalSagaOutcome = (saga) => {
    if (!saga) {
      return;
    }

    if (saga.status === 'APPLIED') {
      onLog('saga-success', `Success: saga ${saga.id} completed successfully.`);
      return;
    }

    if (saga.status === 'ROLLED_BACK') {
      onLog('saga-failure', `Failure: saga ${saga.id} rolled back after a rejected step.`);
      return;
    }

    if (saga.status === 'ROLLED_BACK_FAILED') {
      onLog('saga-failure', `Failure: saga ${saga.id} rollback failed.`);
      return;
    }

    if (saga.status === 'ROLLBACK_INITIATED') {
      onLog('saga-failure', `Failure: saga ${saga.id} entered rollback.`);
    }
  };

  const fetchSagaStatus = async (sagaId) => {
    const response = await fetch('/api/v1/config/sagas');
    if (!response.ok) {
      throw new Error(`HTTP ${response.status}`);
    }

    const sagas = await response.json();
    return sagas.find((saga) => saga.id === sagaId) || null;
  };

  const startSagaPolling = (sagaId) => {
    activeSagaIdRef.current = sagaId;

    const poll = async () => {
      try {
        const saga = await fetchSagaStatus(sagaId);
        if (!saga || activeSagaIdRef.current !== sagaId) {
          return;
        }

        if (saga.status === 'APPLYING') {
          onLog('saga', `Saga ${sagaId} is still applying...`);
          return;
        }

        stopSagaPolling();
        logFinalSagaOutcome(saga);
      } catch (error) {
        onLog('system', `Failed to check saga ${sagaId} status: ${error.message}`);
      }
    };

    poll();
    sagaPollRef.current = setInterval(poll, 1500);
  };

  useEffect(() => () => stopSagaPolling(), []);

  const loadExampleConfig = () => {
    const sampleConfig = JSON.stringify(
      {
        hostname: 'edge-router-01',
        interface: 'ge-0/0/0',
        description: 'Uplink to core',
      },
      null,
      2,
    );
    setNewConfig(sampleConfig);
    localStorage.setItem('netpulse_lastNewConfig', sampleConfig);
    onLog('system', 'Loaded a sample config payload into the editor.');
  };

  const loadRollbackExample = () => {
    const sampleRollback = JSON.stringify(
      {
        rollback: 'restore previous interface settings',
        action: 'revert',
      },
      null,
      2,
    );
    setRollbackConfig(sampleRollback);
    localStorage.setItem('netpulse_lastRollbackConfig', sampleRollback);
    onLog('system', 'Loaded a sample rollback payload into the editor.');
  };

  const copyPayloadSummary = async () => {
    const summary = [
      `Selected devices: ${selectedIds.size}`,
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
