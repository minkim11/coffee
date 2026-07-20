import { check } from 'k6';
import { assertPerformanceTestConfirmed, duration, positiveInteger } from '../lib/config.js';
import { normalUserId, placeOrder } from '../lib/request.js';
import { buildSummary } from '../lib/summary.js';

export const options = {
    scenarios: {
        soak: {
            executor: 'constant-arrival-rate',
            rate: positiveInteger('SOAK_RPS', 30),
            timeUnit: '1s',
            duration: duration('SOAK_DURATION', '30m'),
            preAllocatedVUs: positiveInteger('SOAK_PRE_ALLOCATED_VUS', 60),
            maxVUs: positiveInteger('SOAK_MAX_VUS', 300),
            gracefulStop: '30s',
            tags: { test_type: 'soak' },
        },
    },
    thresholds: {
        unexpected_error_rate: ['rate<0.01'],
        order_error_rate: ['rate<0.01'],
        successful_order_duration: ['p(95)<1000'],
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
