package com.trolleytrends.rules;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The normalised shape every supermarket's data is turned into. Money is held in
 * whole pence so sums never drift.
 */
public final class Model {
    private Model() {}

    /** One order as found on a shop's order list, before its detail is read. */
    public record OrderRef(String orderId, LocalDate date, String status, Long totalPence) {
        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("orderId", orderId);
            m.put("date", date == null ? null : date.toString());
            m.put("status", status);
            m.put("totalPence", totalPence);
            return m;
        }
    }

    /** One line on a receipt. {@code savedPence} is null when the shop doesn't say. */
    public record Item(String name, java.math.BigDecimal quantity, long paidPence, Long savedPence, String promo) {
        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", name);
            m.put("quantity", quantity);
            m.put("paidPence", paidPence);
            m.put("savedPence", savedPence);
            m.put("promo", promo);
            return m;
        }
    }

    /** A fully read order. */
    public record Order(String shop, String orderId, LocalDate date, String status,
                        Long totalPence, Long savedPence, List<Item> items) {
        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("shop", shop);
            m.put("orderId", orderId);
            m.put("date", date == null ? null : date.toString());
            m.put("status", status);
            m.put("totalPence", totalPence);
            m.put("savedPence", savedPence);
            List<Object> list = new ArrayList<>();
            for (Item it : items) list.add(it.toMap());
            m.put("items", list);
            return m;
        }
    }

    /** What reading an order produced, plus anything that looked wrong. */
    public record Result(Order order, List<String> problems) {
        public boolean ok() {
            return problems.isEmpty();
        }
    }
}
