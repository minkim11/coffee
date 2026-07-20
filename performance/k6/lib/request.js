import http from 'k6/http';
import exec from 'k6/execution';
import { loadConfig } from './config.js';
import { recordOrderResponse } from './metrics.js';

const config = loadConfig();

export function placeOrder(userId) {
    const response = http.post(
        `${config.baseUrl}/api/orders`,
        JSON.stringify({ userId, menuId: config.menuId }),
        {
            headers: { 'Content-Type': 'application/json' },
            tags: { endpoint: 'place-order' },
            timeout: __ENV.REQUEST_TIMEOUT || '10s',
        }
    );
    return recordOrderResponse(response);
}

export function normalUserId() {
    return config.normalUserStart
        + (exec.scenario.iterationInTest % config.normalUserCount);
}

export function hotUserId() {
    return config.hotUserStart
        + (exec.scenario.iterationInTest % config.hotUserCount);
}
