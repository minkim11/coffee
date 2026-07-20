package com.example.coffee.menu.infrastructure.redis;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import org.springframework.stereotype.Component;

@Component
public class PopularMenuKeyGenerator {

    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.BASIC_ISO_DATE;
    private static final String KEY_PREFIX = "popular:menu:{popular}:";

    public String dailyRanking(LocalDate date) {
        return KEY_PREFIX + DATE_FORMATTER.format(date);
    }

    public String dailyProcessedOrders(LocalDate date) {
        return KEY_PREFIX + "processed:" + DATE_FORMATTER.format(date);
    }

    public String aggregate() {
        return KEY_PREFIX + "aggregate";
    }

    public String resultCache() {
        return KEY_PREFIX + "result";
    }
}
