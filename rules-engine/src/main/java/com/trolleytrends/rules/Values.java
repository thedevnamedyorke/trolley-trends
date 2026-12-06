package com.trolleytrends.rules;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Turns a raw value pulled from a page into the type a field spec asks for. */
final class Values {
    private Values() {}

    private static final Pattern ISO_DATE = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");
    private static final ZoneId UK = ZoneId.of("Europe/London");

    /**
     * Applies a field spec to a raw value.
     *
     * @param raw       the string or JSON value found on the page, or null
     * @param spec      the field spec from the rules
     * @param fetchedAt the day the page was read, used to work out missing years
     * @param weekday   a weekday name found next to a date, or null
     */
    static Object convert(Object raw, Map<String, Object> spec, LocalDate fetchedAt, String weekday) {
        if (spec.containsKey("const")) return spec.get("const");
        String type = Rules.str(spec, "type", "string");
        Object v = raw;
        if (v instanceof String) {
            String t = ((String) v).trim();
            v = t.isEmpty() ? null : t;
        }
        if (v != null && spec.containsKey("map")) {
            Map<String, Object> map = Rules.obj(spec, "map");
            String key = v.toString();
            v = map.containsKey(key) ? map.get(key) : spec.getOrDefault("mapDefault", key);
        }
        if (v == null) {
            // A default is written in the rules in the field's own terms ("default": 0 on a
            // money field means £0), so it goes through the same conversion.
            v = spec.get("default");
            if (v == null) return null;
        }
        boolean negate = Boolean.TRUE.equals(spec.get("negate"));
        switch (type) {
            case "string":
                return v.toString();
            case "number": {
                BigDecimal n = number(v);
                return negate ? n.negate() : n;
            }
            case "money": {
                long p = pence(v);
                return negate ? -p : p;
            }
            case "date":
                return date(v.toString(), spec, fetchedAt, weekday);
            default:
                throw new IllegalArgumentException("Unknown field type: " + type);
        }
    }

    static BigDecimal number(Object v) {
        if (v instanceof BigDecimal) return (BigDecimal) v;
        String s = v.toString().replaceAll("[^0-9.\\-]", "");
        if (s.isEmpty()) throw new IllegalArgumentException("Not a number: " + v);
        return new BigDecimal(s);
    }

    /** "£1,234.50" → 123450, "79p" → 79, 1.5 → 150. */
    static long pence(Object v) {
        if (v instanceof BigDecimal) return toPence((BigDecimal) v);
        String s = v.toString().trim();
        if (s.matches("^-?\\d+p$")) return Long.parseLong(s.substring(0, s.length() - 1));
        return toPence(number(s));
    }

    private static long toPence(BigDecimal pounds) {
        return pounds.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    private static LocalDate date(String s, Map<String, Object> spec, LocalDate fetchedAt, String weekday) {
        if (ISO_DATE.matcher(s).matches()) return LocalDate.parse(s);
        ZoneId zone = spec.containsKey("zone") ? ZoneId.of(Rules.str(spec, "zone", "")) : UK;
        try {
            return Instant.parse(s).atZone(zone).toLocalDate();
        } catch (DateTimeParseException ignored) {
            // not an instant
        }
        try {
            return OffsetDateTime.parse(s).atZoneSameInstant(zone).toLocalDate();
        } catch (DateTimeParseException ignored) {
            // not an offset date-time
        }
        String pattern = Rules.str(spec, "pattern", null);
        if (pattern == null) throw new IllegalArgumentException("Can't read date '" + s + "' without a pattern");
        DateTimeFormatter f = DateTimeFormatter.ofPattern(pattern, Locale.UK);
        if (pattern.contains("y")) return LocalDate.parse(s, f);
        return inferYear(MonthDay.parse(s, f), weekday, fetchedAt);
    }

    /**
     * Picks the year for a date shown without one. With a weekday ("Tuesday 10 November")
     * it takes the latest year in which that date fell on that weekday, up to two months
     * after the read date to allow for booked deliveries. Without one it takes the latest
     * year not after the read date.
     */
    static LocalDate inferYear(MonthDay md, String weekday, LocalDate fetchedAt) {
        if (fetchedAt == null) throw new IllegalArgumentException("A read date is needed to work out the year");
        DayOfWeek dow = weekday == null ? null : dayOfWeek(weekday);
        LocalDate latest = dow == null ? fetchedAt : fetchedAt.plusDays(60);
        for (int y = fetchedAt.getYear() + 1; y >= fetchedAt.getYear() - 7; y--) {
            if (!md.isValidYear(y)) continue;
            LocalDate d = md.atYear(y);
            if (d.isAfter(latest)) continue;
            if (dow == null || d.getDayOfWeek() == dow) return d;
        }
        throw new IllegalArgumentException("No year fits " + md + (weekday == null ? "" : " on a " + weekday));
    }

    private static final List<DayOfWeek> DAYS = List.of(DayOfWeek.values());

    private static DayOfWeek dayOfWeek(String name) {
        String p = name.trim().toLowerCase(Locale.UK);
        if (p.length() < 3) return null;
        for (DayOfWeek d : DAYS) {
            if (d.name().toLowerCase(Locale.UK).startsWith(p.substring(0, 3))) return d;
        }
        return null;
    }
}
