const fallbackDiscoveryUrl = 'http://localhost:8081';
const fallbackConfigUrl = 'http://localhost:8082';
const fallbackSimulatorUrl = 'http://localhost:8083';

function resolveBaseUrl(envValue, fallback) {
  return envValue && envValue.trim() ? envValue.trim().replace(/\/+$/, '') : fallback;
}

export const DISCOVERY_SERVICE_URL = resolveBaseUrl(
  import.meta.env.VITE_DISCOVERY_SERVICE_URL,
  fallbackDiscoveryUrl,
);

export const CONFIG_SERVICE_URL = resolveBaseUrl(
  import.meta.env.VITE_CONFIG_SERVICE_URL,
  fallbackConfigUrl,
);

export const SIMULATOR_SERVICE_URL = resolveBaseUrl(
  import.meta.env.VITE_SIMULATOR_SERVICE_URL,
  fallbackSimulatorUrl,
);
