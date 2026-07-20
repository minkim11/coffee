import { check } from 'k6';
import { assertPerformanceTestConfirmed, duration, positiveInteger } from '../lib/config.js';
import { placeOrder, normalUserId } from '../lib/request.js';
import { buildSummary } from '../lib/summary.js';

const stageDuration = duration('NORMAL_STAGE_DURATION', '2m');
const rampDuration = duration('NORMAL_RAMP_DURATION', '10s');
const rates = [
    positiveInteger('NORMAL_RPS_1', 10),
    positiveInteger('NORMAL_RPS_2', 25),
    positiveInteger('NORMAL_RPS_3', 50),
    positiveInteger('NORMAL_RPS_4', 100),
];

export const options = {
    scenarios: {
        normal_order: {
            executor: 'ramping-arrival-rate',
            startRate: rates[0],
            timeUnit: '1s',
            preAllocatedVUs: positiveInteger('NORMAL_PRE_ALLOCATED_VUS', 100),
            maxVUs: positiveInteger('NORMAL_MAX_VUS', 500),
            stages: holdEachRate(rates, stageDuration, rampDuration),
            gracefulStop: '30s',
            tags: { test_type: 'normal-order' },
        },
    },
    thresholds: {
        unexpected_error_rate: ['rate<0.01'],
        order_error_rate: ['rate<0.01'],
        successful_order_duration: ['p(95)<1000', 'p(99)<2000'],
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

function holdEachRate(targets, holdDuration, transitionDuration) {
    const stages = [{ target: targets[0], duration: holdDuration }];
    for (let index = 1; index < targets.length; index += 1) {
        stages.push({ target: targets[index], duration: transitionDuration });
        stages.push({ target: targets[index], duration: holdDuration });
    }
    return stages;
}
