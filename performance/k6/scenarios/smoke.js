import { check } from 'k6';
import { assertPerformanceTestConfirmed } from '../lib/config.js';
import { placeOrder, normalUserId } from '../lib/request.js';
import { buildSummary } from '../lib/summary.js';

export const options = {
    scenarios: {
        smoke: {
            executor: 'shared-iterations',
            vus: 1,
            iterations: 5,
            maxDuration: '30s',
            tags: { test_type: 'smoke' },
        },
    },
    thresholds: {
        successful_orders: ['count==5'],
        unexpected_error_rate: ['rate==0'],
        order_error_rate: ['rate==0'],
    },
    summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
    assertPerformanceTestConfirmed();
}

export default function () {
    const result = placeOrder(normalUserId());
    check(result, { 'order is created': (value) => value.success });
}

export function handleSummary(data) {
    return buildSummary(data);
}
