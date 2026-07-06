import { useState } from 'react';
import { Rocket } from 'lucide-react';
import { DISCOVERY_SERVICE_URL } from '../config/serviceUrls';

export default function SubnetScanner({ onLog, onScanComplete }) {
  const [subnet, setSubnet] = useState(() => {
    return localStorage.getItem('netpulse_lastSubnet') || '';
  });
  const [loading, setLoading] = useState(false);

  const handleSubnetChange = (e) => {
    const value = e.target.value;
    setSubnet(value);
    localStorage.setItem('netpulse_lastSubnet', value);
  };

  const handleScan = async () => {
    const controller = new AbortController();
    const timeoutId = setTimeout(() => controller.abort(), 10000);

    setLoading(true);
    onLog('system', `Sending scan request for subnet: ${subnet}`);
    try {
      const response = await fetch(`${DISCOVERY_SERVICE_URL}/api/v1/discovery/scan?subnet=${encodeURIComponent(subnet)}`, {
        method: 'POST',
        signal: controller.signal,
      });
      if (!response.ok) {
        throw new Error(`HTTP ${response.status}`);
      }

      const data = await response.json();
      if (!data?.jobId) {
        throw new Error('Scan response did not include a job ID');
      }

      onLog('system', `Scan queued successfully. Job ID: ${data.jobId}`);
      onScanComplete?.({ ...data, subnet });
    } catch (error) {
      const message = error.name === 'AbortError'
        ? `Discovery service did not respond at ${DISCOVERY_SERVICE_URL}`
        : error.message;
      onLog('scan-failure', `Scan request failed for ${subnet || 'the selected subnet'}: ${message}`);
    } finally {
      clearTimeout(timeoutId);
      setLoading(false);
    }
  };

  return (
    <div className="glass-panel">
      <div className="panel-title">
        <span className="panel-icon">⊙</span>
        <span>AUTO-DISCOVERY SCAN</span>
      </div>
      <div className="form-group">
        <label htmlFor="subnetInput">Subnet Target (CIDR)</label>
        <input 
          type="text" 
          id="subnetInput" 
          value={subnet} 
          onChange={handleSubnetChange}
          placeholder="e.g. 192.168.1.0/29" 
        />
      </div>
      <button 
        className="btn btn-discovery" 
        id="btnScan" 
        onClick={handleScan}
        disabled={loading || !subnet}
      >
        <Rocket size={16} />
        {loading ? 'Scanning...' : 'Trigger Subnet Discovery'}
      </button>
    </div>
  );
}
