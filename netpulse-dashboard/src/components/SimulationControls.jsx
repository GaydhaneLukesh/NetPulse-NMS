import React from 'react';

export default function SimulationControls({ devices, failureInjectedIds, onToggleFailure }) {
  const activeDevices = devices.filter((d) => d.status === 'ACTIVE');

  return (
    <div className="glass-panel">
      <div className="panel-title">
        <span className="panel-icon panel-icon-warn">⚠</span>
        <span>SIMULATION CONTROLS</span>
        <span className="panel-badge">{activeDevices.length} active</span>
      </div>
      <div className="panel-description" style={{ fontSize: '12px', color: 'var(--text-muted)', lineHeight: '1.4' }}>
        Toggle failure parameters on mock southbound ports to test Circuit Breakers and Rollbacks.
      </div>
      {activeDevices.length === 0 ? (
        <div style={{ fontSize: '12px', color: 'var(--text-muted)', fontStyle: 'italic', padding: '12px 0', textAlign: 'center' }}>
          Scan a subnet first to see discovered network switches.
        </div>
      ) : (
        <div className="simulation-list" style={{ display: 'flex', flexDirection: 'column', gap: '8px', maxHeight: '180px', overflowY: 'auto', paddingRight: '4px' }}>
          {activeDevices.map((dev) => (
            <div key={dev.id} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', background: 'rgba(15, 23, 42, 0.4)', padding: '6px 10px', borderRadius: '8px', border: '1px solid var(--border-glow)' }}>
              <div style={{ display: 'flex', flexDirection: 'column', gap: '2px', minWidth: 0, paddingRight: '8px' }}>
                <span style={{ fontSize: '12px', fontWeight: 600, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{dev.name}</span>
                <span style={{ fontSize: '11px', color: 'var(--text-muted)' }}><code>{dev.ipAddress}</code></span>
              </div>
              <label className="switch" style={{ flexShrink: 0 }}>
                <input
                  type="checkbox"
                  checked={failureInjectedIds.has(dev.id)}
                  onChange={(e) => onToggleFailure(dev.id, e.target.checked)}
                />
                <span className="slider" />
              </label>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
