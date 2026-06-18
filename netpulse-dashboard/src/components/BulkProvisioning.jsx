import React, { useState } from 'react';
import { Zap } from 'lucide-react';

export default function BulkProvisioning({ selectedIds, onLog, onSagaStarted }) {
  const [newConfig, setNewConfig] = useState('ntp server 10.0.0.1 prefer');
  const [rollbackConfig, setRollbackConfig] = useState('no ntp server 10.0.0.1');
  const [loading, setLoading] = useState(false);

  const handlePush = async () => {
    const elementIds = Array.from(selectedIds);

    if (elementIds.length === 0) {
      window.alert('Please select at least one ACTIVE device to apply configuration.');
      return;
    }

    setLoading(true);
    onLog('system', `Initiating Bulk Config Saga on ${elementIds.length} elements...`);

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
      onSagaStarted?.(data);
    } catch (error) {
      onLog('system', `Saga trigger failed: ${error.message}`);
    } finally {
      setLoading(false);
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
          onChange={(e) => setNewConfig(e.target.value)}
        />
      </div>

      <div className="form-group">
        <label htmlFor="rollbackConfigText">Compensating Rollback Config</label>
        <textarea
          id="rollbackConfigText"
          value={rollbackConfig}
          onChange={(e) => setRollbackConfig(e.target.value)}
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
    </div>
  );
}
