package com.trolleytrends.rules;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Small helpers for reading the parsed rules and walking JSON. */
final class Rules {
    private Rules() {}

    static String str(Map<String, Object> m, String key, String def) {
        Object v = m.get(key);
        return v == null ? def : v.toString();
    }

    static int integer(Map<String, Object> m, String key, int def) {
        Object v = m.get(key);
        if (v == null) return def;
        if (v instanceof BigDecimal) return ((BigDecimal) v).intValueExact();
        return Integer.parseInt(v.toString());
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> obj(Map<String, Object> m, String key) {
        Object v = m.get(key);
        if (v == null) return null;
        if (!(v instanceof Map)) throw new IllegalArgumentException("'" + key + "' should be an object");
        return (Map<String, Object>) v;
    }

    static Map<String, Object> need(Map<String, Object> m, String key) {
        Map<String, Object> v = obj(m, key);
        if (v == null) throw new IllegalArgumentException("Rules are missing '" + key + "'");
        return v;
    }

    @SuppressWarnings("unchecked")
    static List<Object> list(Map<String, Object> m, String key) {
        Object v = m.get(key);
        if (v == null) return null;
        if (!(v instanceof List)) throw new IllegalArgumentException("'" + key + "' should be a list");
        return (List<Object>) v;
    }

    /** Field specs may be written as a bare string; this turns that into {key: value}. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> spec(Object v, String bareKey) {
        if (v instanceof Map) return (Map<String, Object>) v;
        if (v instanceof String) return Map.of(bareKey, v);
        throw new IllegalArgumentException("A field spec should be a string or an object");
    }

    /** Follows a dotted path such as "product.totalAdjustment.value" or "items.0.name". */
    @SuppressWarnings("unchecked")
    static Object path(Object root, String path) {
        if (path == null || path.isEmpty() || path.equals("$")) return root;
        Object cur = root;
        for (String part : path.split("\\.")) {
            if (cur instanceof Map) {
                cur = ((Map<String, Object>) cur).get(part);
            } else if (cur instanceof List && part.matches("\\d+")) {
                List<Object> l = (List<Object>) cur;
                int idx = Integer.parseInt(part);
                cur = idx < l.size() ? l.get(idx) : null;
            } else {
                return null;
            }
            if (cur == null) return null;
        }
        return cur;
    }
}
