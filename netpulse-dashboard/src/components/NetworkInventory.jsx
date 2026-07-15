import { useEffect, useMemo, useState } from 'react';
import { ChevronLeft, ChevronRight, ChevronsLeft, ChevronsRight, RefreshCw } from 'lucide-react';
import DeviceTableSkeleton from './DeviceTableSkeleton';

function StatusBadge({ status }) {
  const normalized = (status || 'pending').toLowerCase();
  return <span className={`status-badge ${normalized}`}>{status}</span>;
}

function getMetricColor(pct, type) {
  const isCpu = type === 'cpu';
  const critical = isCpu ? 90 : 85;
  const warning = isCpu ? 75 : 70;
  const moderate = 40;

  if (pct >= critical) {
    return 'var(--color-danger)'; // Red (#f87171)
  }
  if (pct >= warning) {
    return 'var(--color-warning)'; // Yellow/Orange (#fbbf24)
  }
  if (pct >= moderate) {
    return 'var(--color-primary)'; // Blue (#38bdf8)
  }
  return 'var(--color-success)'; // Green (#34d399)
}

function MetricBar({ value, type }) {
  if (value === null || value === undefined) {
    return (
      <span style={{ color: 'var(--text-muted)', fontSize: '12px', fontWeight: 500 }}>
        N/A
      </span>
    );
  }
  const pct = value;
  const color = getMetricColor(pct, type);
  return (
    <div className="metric-pulse">
      <span style={{ fontSize: '12px', width: '30px', fontWeight: 600, color: color }}>{pct}%</span>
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
  failureInjectedIds,
  onToggleSelect,
  onToggleFailure,
  onRefresh,
  scanLabel,
  hasScan,
  scanStatus,
}) {
  const pageSize = 10;
  const [currentPage, setCurrentPage] = useState(1);
  const scanInProgress = scanStatus === 'IN_PROGRESS';

  const totalPages = Math.max(1, Math.ceil(devices.length / pageSize));
  const safeCurrentPage = Math.min(currentPage, totalPages);

  useEffect(() => {
    setCurrentPage((page) => Math.min(page, totalPages));
  }, [totalPages]);

  const paginatedDevices = useMemo(() => {
    const start = (safeCurrentPage - 1) * pageSize;
    return devices.slice(start, start + pageSize);
  }, [devices, safeCurrentPage]);

  const visiblePages = useMemo(() => {
    if (totalPages <= 7) {
      return Array.from({ length: totalPages }, (_, index) => index + 1);
    }

    const windowSize = 5;
    const halfWindow = Math.floor(windowSize / 2);
    let start = Math.max(2, safeCurrentPage - halfWindow);
    let end = Math.min(totalPages - 1, start + windowSize - 1);
    start = Math.max(2, end - windowSize + 1);

    const pages = [1];

    if (start > 2) {
      pages.push('ellipsis-start');
    }

    for (let page = start; page <= end; page += 1) {
      pages.push(page);
    }

    if (end < totalPages - 1) {
      pages.push('ellipsis-end');
    }

    pages.push(totalPages);
    return pages;
  }, [safeCurrentPage, totalPages]);

  const goToPage = (page) => {
    setCurrentPage(Math.min(Math.max(page, 1), totalPages));
  };

  const firstItem = devices.length === 0 ? 0 : (safeCurrentPage - 1) * pageSize + 1;
  const lastItem = Math.min(safeCurrentPage * pageSize, devices.length);

  return (
    <div className="glass-panel" style={{ flexGrow: 1 }}>
      <div className="panel-title">
        <span>
          <span className="panel-icon">⋞</span>
          NETWORK ELEMENT INVENTORY
          {scanLabel ? ` — ${scanLabel}` : ''}
        </span>
        <button
          type="button"
          className="btn"
          style={{ padding: '6px 12px', fontSize: '12px' }}
          onClick={onRefresh}
          disabled={loading || scanInProgress || !hasScan}
        >
          <RefreshCw size={14} className={loading || scanInProgress ? 'refresh-icon' : ''} />
          Refresh
        </button>
      </div>

      <div className="device-grid-container">
        <table className="device-table">
          <colgroup>
            <col className="col-select" />
            <col className="col-device" />
            <col className="col-ip" />
            <col className="col-vendor" />
            <col className="col-software" />
            <col className="col-status" />
            <col className="col-cpu" />
            <col className="col-mem" />
            <col className="col-failure" />
          </colgroup>
          <thead>
            <tr>
              <th>Select</th>
              <th>Device Name</th>
              <th>IP Address</th>
              <th>Vendor</th>
              <th>Software</th>
              <th>Status</th>
              <th>CPU</th>
              <th>Mem</th>
              <th>Inject Failure</th>
            </tr>
          </thead>
          <tbody>
            {loading || scanInProgress ? (
              <DeviceTableSkeleton rows={pageSize} />
            ) : devices.length === 0 ? (
              <tr>
                <td colSpan={9} style={{ textAlign: 'center', color: 'var(--text-muted)' }}>
                  {scanInProgress
                    ? 'Scan is running. Inventory will refresh when the job completes.'
                    : hasScan
                    ? 'No devices were found for the latest scanned subnet.'
                    : 'No subnet has been scanned yet. Run a subnet scan to load devices.'}
                </td>
              </tr>
            ) : (
              paginatedDevices.map((dev) => {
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
                      <MetricBar value={dev.cpuUsage} type="cpu" />
                    </td>
                    <td>
                      <MetricBar value={dev.memoryUsage} type="mem" />
                    </td>
                    <td>
                      <label className="switch">
                        <input
                          type="checkbox"
                          checked={failureInjectedIds.has(dev.id)}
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

      {devices.length > 0 && (
        <div className="pagination-bar">
          <div className="pagination-summary">
            Showing <strong>{firstItem}</strong> to <strong>{lastItem}</strong> of{' '}
            <strong>{devices.length}</strong> devices
          </div>

          <div
            className="pagination-controls"
            role="navigation"
            aria-label="Device table pagination"
          >
            <button
              type="button"
              className="pagination-button"
              onClick={() => goToPage(1)}
              disabled={safeCurrentPage === 1}
              aria-label="First page"
            >
              <ChevronsLeft size={14} />
            </button>
            <button
              type="button"
              className="pagination-button"
              onClick={() => goToPage(safeCurrentPage - 1)}
              disabled={safeCurrentPage === 1}
              aria-label="Previous page"
            >
              <ChevronLeft size={14} />
            </button>

            {visiblePages.map((page) =>
              page === 'ellipsis-start' || page === 'ellipsis-end' ? (
                <span key={page} className="pagination-ellipsis">
                  ...
                </span>
              ) : (
                <button
                  key={page}
                  type="button"
                  className={`pagination-button ${page === safeCurrentPage ? 'active' : ''}`}
                  onClick={() => goToPage(page)}
                  aria-current={page === safeCurrentPage ? 'page' : undefined}
                >
                  {page}
                </button>
              ),
            )}

            <button
              type="button"
              className="pagination-button"
              onClick={() => goToPage(safeCurrentPage + 1)}
              disabled={safeCurrentPage === totalPages}
              aria-label="Next page"
            >
              <ChevronRight size={14} />
            </button>
            <button
              type="button"
              className="pagination-button"
              onClick={() => goToPage(totalPages)}
              disabled={safeCurrentPage === totalPages}
              aria-label="Last page"
            >
              <ChevronsRight size={14} />
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
