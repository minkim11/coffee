import { check } from 'k6';
import { assertPerformanceTestConfirmed, duration, positiveInteger } from '../lib/config.js';
import { hotUserId, placeOrder } from '../lib/request.js';
import { buildSummary } from '../lib/summary.js';

export const options = {
    scenarios: {
        hot_user: {
            executor: 'constant-arrival-rate',
            rate: positiveInteger('HOT_USER_RPS', 50),
            timeUnit: '1s',
            duration: duration('HOT_USER_DURATION', '5m'),
            preAllocatedVUs: positiveInteger('HOT_USER_PRE_ALLOCATED_VUS', 100),
            maxVUs: positiveInteger('HOT_USER_MAX_VUS', 300),
            gracefulStop: '30s',
            tags: { test_type: 'hot-user' },
        },
    },
    thresholds: {
        unexpected_error_rate: ['rate<0.01'],
    },
    summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
    assertPerformanceTestConfirmed();
}

export default function () {
    const result = placeOrder(hotUserId());
    check(result, {
        'order is created or lock times out': (value) => value.success || value.lockTimeout,
    });
}

export function handleSummary(data) {
    return buildSummary(data);
}
