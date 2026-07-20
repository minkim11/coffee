const REPORTED_METRICS = [
    'http_reqs',
    'successful_orders',
    'successful_order_duration',
    'order_error_rate',
    'unexpected_error_rate',
    'lock_timeout_rate',
    'functional_error_rate',
    'dropped_iterations',
];

export function buildSummary(data) {
    const resultFile = __ENV.RESULT_FILE || 'performance/results/raw/result.json';
    const lines = ['\nCoffee performance summary'];

    for (const name of REPORTED_METRICS) {
        const metric = data.metrics[name];
        if (metric) {
            lines.push(`${name}: ${JSON.stringify(metric.values)}`);
        }
    }
    lines.push('');

    return {
        stdout: `${lines.join('\n')}\n`,
        [resultFile]: JSON.stringify(data, null, 2),
    };
}
