package com.slsmart.inventory.domain;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/** Número humano de transferência, inventário ou pedido (único por empresa). */
public final class DocumentNumbers {

    private static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE;

    private DocumentNumbers() {
    }

    public static String next(String prefix, Clock clock) {
        String day = DAY.format(LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC));
        return prefix + "-" + day + "-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
    }
}
