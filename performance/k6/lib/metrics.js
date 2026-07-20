import { Counter, Rate, Trend } from 'k6/metrics';

export const successfulOrders = new Counter('successful_orders');
export const successfulOrderDuration = new Trend('successful_order_duration', true);
export const orderErrorRate = new Rate('order_error_rate');
export const unexpectedErrorRate = new Rate('unexpected_error_rate');
export const lockTimeoutRate = new Rate('lock_timeout_rate');
export const functionalErrorRate = new Rate('functional_error_rate');

const FUNCTIONAL_ERROR_CODES = new Set([
    'INVALID_REQUEST',
    'USER_NOT_FOUND',
    'MENU_NOT_FOUND',
    'MENU_NOT_AVAILABLE',
    'POINT_NOT_ENOUGH',
]);

export function recordOrderResponse(response) {
    const success = response.status === 201 && responseBodyHasSuccess(response);
    const errorCode = success ? null : readErrorCode(response);
    const lockTimeout = response.status === 503 && errorCode === 'LOCK_TIMEOUT';
    const functionalError = FUNCTIONAL_ERROR_CODES.has(errorCode);
    const unexpectedError = !success && !lockTimeout && !functionalError;

    orderErrorRate.add(!success);
    unexpectedErrorRate.add(unexpectedError);
    lockTimeoutRate.add(lockTimeout);
    functionalErrorRate.add(functionalError);

    if (success) {
        successfulOrders.add(1);
        successfulOrderDuration.add(response.timings.duration);
    }

    return { success, errorCode, lockTimeout, functionalError, unexpectedError };
}

function responseBodyHasSuccess(response) {
    try {
        return response.json('success') === true;
    } catch (error) {
        return false;
    }
}

function readErrorCode(response) {
    try {
        return response.json('error.code');
    } catch (error) {
        return null;
    }
}
