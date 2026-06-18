import { RefreshCw } from 'lucide-react';

function StatusBadge({ status }) {
  const normalized = (status || 'pending').toLowerCase();
  return <span className={`status-badge ${normalized}`}>{status}</span>;
}

function MetricBar({ value, color }) {
  const pct = value ?? 0;
  return (
    <div className="metric-pulse">
      <span style={{ fontSize: '12px', width: '30px', fontWeight: 500 }}>{pct}%</span>
      <div className="metric-bar">
        <div
          className="metric-progress"
          style={{ width: `${pct}%`, backgroundColor: color }}
        />
      </div>
    </div>
  );
}

export default function NetworkInventory({
  devices,
  loading,
  selectedIds,
  onToggleSelect,
  onToggleFailure,
  onRefresh,
}) {
  return (
    <div className="glass-panel" style={{ flexGrow: 1 }}>
      <div className="panel-title">
        <span>Network Elements Inventory</span>
        <button
          type="button"
          className="btn"
          style={{ padding: '6px 12px', fontSize: '12px' }}
          onClick={onRefresh}
          disabled={loading}
        >
          <RefreshCw size={14} className={loading ? 'refresh-icon' : ''} />
          Refresh
        </button>
      </div>

      <div className="device-grid-container">
        <table>
          <thead>
            <tr>
              <th>Select</th>
              <th>Device Name</th>
              <th>IP Address</th>
              <th>Vendor</th>
              <th>Software</th>
              <th>Status</th>
              <th>CPU Usage</th>
              <th>Mem Usage</th>
              <th>Inject Failure</th>
            </tr>
          </thead>
          <tbody>
            {devices.length === 0 ? (
              <tr>
                <td colSpan={9} style={{ textAlign: 'center', color: 'var(--text-muted)' }}>
                  No discovered elements yet. Run a subnet scan.
                </td>
              </tr>
            ) : (
              devices.map((dev) => {
                const isActive = dev.status === 'ACTIVE';
                const isSelected = selectedIds.has(dev.id);

                return (
                  <tr key={dev.id}>
                    <td>
                      <input
                        type="checkbox"
                        checked={isSelected}
                        disabled={!isActive}
                        onChange={() => onToggleSelect(dev.id)}
                      />
                    </td>
                    <td>
                      <strong>{dev.name}</strong>
                    </td>
                    <td>
                      <code>{dev.ipAddress}</code>
                    </td>
                    <td>{dev.vendor}</td>
                    <td>
                      <span style={{ color: 'var(--text-muted)' }}>
                        {dev.softwareVersion || 'N/A'}
                      </span>
                    </td>
                    <td>
                      <StatusBadge status={dev.status} />
                    </td>
                    <td>
                      <MetricBar value={dev.cpuUsage} />
                    </td>
                    <td>
                      <MetricBar value={dev.memoryUsage} color="#a855f7" />
                    </td>
                    <td>
                      <label className="switch">
                        <input
                          type="checkbox"
                          onChange={(e) => onToggleFailure(dev.id, e.target.checked)}
                        />
                        <span className="slider" />
                      </label>
                    </td>
                  </tr>
                );
              })
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
