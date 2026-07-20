const DEFAULTS = {
    baseUrl: 'http://localhost:8080',
    menuId: 900001,
    normalUserStart: 1000001,
    normalUserCount: 1000,
    hotUserStart: 2000001,
    hotUserCount: 5,
};

export function loadConfig() {
    return {
        baseUrl: (__ENV.BASE_URL || DEFAULTS.baseUrl).replace(/\/$/, ''),
        menuId: positiveInteger('MENU_ID', DEFAULTS.menuId),
        normalUserStart: positiveInteger('NORMAL_USER_START', DEFAULTS.normalUserStart),
        normalUserCount: positiveInteger('NORMAL_USER_COUNT', DEFAULTS.normalUserCount),
        hotUserStart: positiveInteger('HOT_USER_START', DEFAULTS.hotUserStart),
        hotUserCount: positiveInteger('HOT_USER_COUNT', DEFAULTS.hotUserCount),
    };
}

export function assertPerformanceTestConfirmed() {
    if (__ENV.PERF_TEST_CONFIRMED !== 'true') {
        throw new Error(
            'Set PERF_TEST_CONFIRMED=true only after verifying the dedicated performance environment.'
        );
    }
}

export function positiveInteger(name, defaultValue) {
    const rawValue = __ENV[name];
    const value = rawValue === undefined || rawValue === ''
        ? defaultValue
        : Number(rawValue);
    if (!Number.isInteger(value) || value <= 0) {
        throw new Error(`${name} must be a positive integer.`);
    }
    return value;
}

export function duration(name, defaultValue) {
    const value = __ENV[name] || defaultValue;
    if (!/^\d+(ms|s|m|h)$/.test(value)) {
        throw new Error(`${name} must use a k6 duration such as 30s, 5m, or 1h.`);
    }
    return value;
}
