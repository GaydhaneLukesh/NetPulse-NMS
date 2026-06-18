import { useState } from 'react';
import { Rocket } from 'lucide-react';

export default function SubnetScanner({ onLog, onScanComplete }) {
  const [subnet, setSubnet] = useState('192.168.1.0/29');
  const [loading, setLoading] = useState(false);

  const handleScan = async () => {
    setLoading(true);
    onLog('system', `Sending scan request for subnet: ${subnet}`);
    try {
      const response = await fetch(`/api/v1/discovery/scan?subnet=${encodeURIComponent(subnet)}`, {
        method: 'POST',
      });
      const data = await response.json();
      onLog('system', `Scan queued successfully. Job ID: ${data.jobId}`);
      onScanComplete?.();
    } catch (error) {
      onLog('system', `Scan request failed: ${error.message}`);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="glass-panel">
      <div className="panel-title">
        <span>Subnet Scanner</span>
      </div>
      <div className="form-group">
        <label htmlFor="subnetInput">Target Subnet CIDR</label>
        <input 
          type="text" 
          id="subnetInput" 
          value={subnet} 
          onChange={(e) => setSubnet(e.target.value)}
          placeholder="e.g. 192.168.1.0/29" 
        />
      </div>
      <button 
        className="btn" 
        id="btnScan" 
        onClick={handleScan}
        disabled={loading || !subnet}
      >
        <Rocket size={16} />
        {loading ? 'Scanning Subnet...' : 'Scan Network Range'}
      </button>
    </div>
  );
}
