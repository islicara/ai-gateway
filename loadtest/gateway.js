import http from 'k6/http';
import { check } from 'k6';
import { Counter } from 'k6/metrics';

const gatewayUrl = __ENV.GATEWAY_URL || 'http://localhost:8090';
const adminUrl = __ENV.ADMIN_URL || 'http://localhost:8081';
const adminToken = __ENV.ADMIN_TOKEN;
const clientCount = parseInt(__ENV.CLIENTS || '50', 10);
const steadyRate = parseInt(__ENV.RATE || '300', 10);
const hotRate = parseInt(__ENV.HOT_RATE || '50', 10);
const duration = __ENV.DURATION || '60s';

const limited = new Counter('rate_limited_responses');
const expected = http.expectedStatuses(200, 429);

export const options = {
  scenarios: {
    warmup: {
      executor: 'constant-arrival-rate',
      exec: 'steady',
      rate: 50,
      timeUnit: '1s',
      duration: '15s',
      preAllocatedVUs: 20,
      maxVUs: 100,
    },
    steady: {
      executor: 'constant-arrival-rate',
      exec: 'steady',
      startTime: '15s',
      rate: steadyRate,
      timeUnit: '1s',
      duration: duration,
      preAllocatedVUs: 50,
      maxVUs: 500,
    },
    hot: {
      executor: 'constant-arrival-rate',
      exec: 'hot',
      startTime: '15s',
      rate: hotRate,
      timeUnit: '1s',
      duration: duration,
      preAllocatedVUs: 10,
      maxVUs: 100,
    },
  },
  thresholds: {
    'http_req_duration{scenario:steady}': ['p(95)<100', 'p(99)<250'],
    'http_req_failed{scenario:steady}': ['rate<0.001'],
    'http_req_failed{scenario:hot}': ['rate<0.001'],
    'checks{scenario:steady}': ['rate>0.999'],
    'http_reqs{scenario:steady}': ['count>10000'],
    'dropped_iterations': ['count<500'],
    'rate_limited_responses{scenario:steady}': ['count>=0'],
    'rate_limited_responses{scenario:hot}': ['count>=0'],
  },
};

export function setup() {
  if (!adminToken) {
    throw new Error('ADMIN_TOKEN must be set');
  }
  const params = {
    headers: { Authorization: `Bearer ${adminToken}`, 'Content-Type': 'application/json' },
  };
  const keys = [];
  for (let i = 0; i < clientCount; i++) {
    const created = http.post(
      `${adminUrl}/admin/clients`,
      JSON.stringify({ name: `k6-${Date.now()}-${i}`, plan: 'pro' }),
      params);
    if (created.status !== 201) {
      throw new Error(`creating a client failed with status ${created.status}`);
    }
    const issued = http.post(`${adminUrl}/admin/clients/${created.json('id')}/keys`, null, params);
    if (issued.status !== 201) {
      throw new Error(`issuing a key failed with status ${issued.status}`);
    }
    keys.push(issued.json('apiKey'));
  }
  return { keys };
}

function call(key) {
  const item = Math.floor(Math.random() * 1000);
  return http.get(`${gatewayUrl}/api/items/${item}`, {
    headers: { 'X-API-Key': key },
    responseCallback: expected,
  });
}

export function steady(data) {
  const pool = data.keys.length > 1 ? data.keys.slice(1) : data.keys;
  const response = call(pool[Math.floor(Math.random() * pool.length)]);
  check(response, { 'status is 200 or 429': (r) => r.status === 200 || r.status === 429 });
  if (response.status === 429) {
    limited.add(1, { scenario: 'steady' });
  }
}

export function hot(data) {
  const response = call(data.keys[0]);
  check(response, { 'status is 200 or 429': (r) => r.status === 200 || r.status === 429 });
  if (response.status === 429) {
    limited.add(1, { scenario: 'hot' });
  }
}
