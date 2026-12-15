package com.slsmart.catalog.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.Set;

/**
 * Vigência de uma promoção no horário local da loja.
 *
 * <p>{@code daysMask} usa bits ISO: segunda = 1, terça = 2, ..., domingo = 64. Sem janela de horário, a
 * promoção vale o dia inteiro. Quando {@code endTime <= startTime}, a janela atravessa a meia-noite e
 * o dia considerado (para dias da semana e período) é o do início da janela.
 */
public record PriceSchedule(LocalDate startDate, LocalDate endDate, int daysMask, LocalTime startTime,
                            LocalTime endTime) {

    public static final int ALL_DAYS = 127;

    public static int mask(Set<DayOfWeek> days) {
        int mask = 0;
        for (DayOfWeek day : days) {
            mask |= bit(day);
        }
        return mask;
    }

    public static Set<DayOfWeek> days(int mask) {
        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        for (DayOfWeek day : DayOfWeek.values()) {
            if ((mask & bit(day)) != 0) {
                days.add(day);
            }
        }
        return days;
    }

    public boolean hasTimeWindow() {
        return startTime != null && endTime != null;
    }

    public boolean isActiveAt(LocalDateTime local) {
        LocalDate day = local.toLocalDate();
        if (hasTimeWindow()) {
            LocalTime time = local.toLocalTime();
            boolean crossesMidnight = !endTime.isAfter(startTime);
            if (!crossesMidnight) {
                if (time.isBefore(startTime) || !time.isBefore(endTime)) {
                    return false;
                }
            } else if (time.isBefore(endTime)) {
                day = day.minusDays(1);
            } else if (time.isBefore(startTime)) {
                return false;
            }
        }
        return withinDates(day) && (daysMask & bit(day.getDayOfWeek())) != 0;
    }

    private boolean withinDates(LocalDate day) {
        return (startDate == null || !day.isBefore(startDate)) && (endDate == null || !day.isAfter(endDate));
    }

    private static int bit(DayOfWeek day) {
        return 1 << (day.getValue() - 1);
    }
}
