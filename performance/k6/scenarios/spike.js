import { check } from 'k6';
import { assertPerformanceTestConfirmed, duration, positiveInteger } from '../lib/config.js';
import { hotUserId, placeOrder } from '../lib/request.js';
import { buildSummary } from '../lib/summary.js';

const lowRate = positiveInteger('SPIKE_LOW_RPS', 10);
const highRate = positiveInteger('SPIKE_HIGH_RPS', 200);

export const options = {
    scenarios: {
        spike: {
            executor: 'ramping-arrival-rate',
            startRate: lowRate,
            timeUnit: '1s',
            preAllocatedVUs: positiveInteger('SPIKE_PRE_ALLOCATED_VUS', 200),
            maxVUs: positiveInteger('SPIKE_MAX_VUS', 1000),
            stages: [
                { target: lowRate, duration: duration('SPIKE_BASE_DURATION', '1m') },
                { target: highRate, duration: duration('SPIKE_RAMP_UP_DURATION', '5s') },
                { target: highRate, duration: duration('SPIKE_HIGH_DURATION', '30s') },
                { target: lowRate, duration: duration('SPIKE_RAMP_DOWN_DURATION', '5s') },
                { target: lowRate, duration: duration('SPIKE_RECOVERY_DURATION', '2m') },
            ],
            gracefulStop: '30s',
            tags: { test_type: 'spike' },
        },
    },
    thresholds: {
        unexpected_error_rate: ['rate<0.05'],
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
