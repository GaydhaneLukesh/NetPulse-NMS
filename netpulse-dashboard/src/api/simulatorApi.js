import { SIMULATOR_SERVICE_URL } from '../config/serviceUrls';

export async function setFailureInjection(elementId, inject) {
  const response = await fetch(
    `${SIMULATOR_SERVICE_URL}/api/v1/simulator/inject-failure?elementId=${encodeURIComponent(elementId)}&inject=${inject}`,
    { method: 'POST' },
  );

  if (!response.ok) {
    throw new Error(`HTTP ${response.status}`);
  }
}

export async function syncFailureInjectionForElements(elementIds, failureInjectedIds) {
  await Promise.all(
    elementIds.map((elementId) => setFailureInjection(elementId, failureInjectedIds.has(elementId))),
  );
}
