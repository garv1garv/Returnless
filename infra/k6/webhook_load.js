import http from 'k6/http';
import { check } from 'k6';

export const options = {
  vus: 20,
  duration: '30s',
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<250'],
  },
};

const URL = __ENV.TARGET_URL || 'http://localhost:8080/webhooks/shopify/00000000-0000-0000-0000-000000000001';

export default function () {
  const payload = JSON.stringify({ id: `k6-${__VU}-${__ITER}`, total_price: '1499.00' });
  const res = http.post(URL, payload, {
    headers: { 'Content-Type': 'application/json' },
  });
  check(res, { 'status is 200 or 401': (r) => r.status === 200 || r.status === 401 });
}
