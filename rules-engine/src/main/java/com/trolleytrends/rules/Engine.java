package com.trolleytrends.rules;

import com.trolleytrends.rules.Model.Item;
import com.trolleytrends.rules.Model.Order;
import com.trolleytrends.rules.Model.OrderRef;
import com.trolleytrends.rules.Model.Result;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads one supermarket's raw pages into {@link Order}s, following that shop's rules file.
 *
 * The engine never fetches anything. The app's WebView collector fetches pages using the
 * "acquire" half of the rules; this class only applies the "extract" half, so it can be
 * tested against saved examples without signing in anywhere.
 */
public final class Engine {
    /** Bump when the engine learns a rule feature that older rules files can't rely on. */
    public static final int VERSION = 1;

    private final Map<String, Object> rules;
    private final String shop;

    public Engine(Map<String, Object> rules) {
        this.rules = rules;
        this.shop = Rules.str(rules, "shop", null);
        if (shop == null) throw new IllegalArgumentException("Rules are missing 'shop'");
        int needs = Rules.integer(rules, "minEngineVersion", 1);
        if (needs > VERSION) {
            throw new IllegalStateException("Rules for " + shop + " need engine v" + needs + ", this is v" + VERSION);
        }
    }

    public static Engine load(String rulesJson) {
        return new Engine(Json.parseObject(rulesJson));
    }

    public String shop() {
        return shop;
    }

    public Map<String, Object> rules() {
        return rules;
    }

    // ------------------------------------------------------------- order list

    /** Reads one page of a shop's order list into references to fetch in detail. */
    public List<OrderRef> readOrderList(String raw, LocalDate fetchedAt) {
        Map<String, Object> ex = Rules.need(Rules.need(rules, "orderList"), "extract");
        String format = Rules.str(ex, "format", "json");
        List<OrderRef> out = new ArrayList<>();
        switch (format) {
            case "json": {
                Object root = Json.parse(raw);
                Map<String, Object> fields = Rules.need(ex, "fields");
                for (Object rec : records(root, Rules.str(ex, "records", "$"))) {
                    String id = (String) jsonField(rec, fields, "orderId", fetchedAt, "string");
                    if (id == null) continue;
                    out.add(new OrderRef(id,
                            (LocalDate) jsonField(rec, fields, "date", fetchedAt, "date"),
                            (String) jsonField(rec, fields, "status", fetchedAt, "string"),
                            (Long) jsonField(rec, fields, "total", fetchedAt, "money")));
                }
                break;
            }
            case "html-regex": {
                Pattern p = Pattern.compile(Rules.str(ex, "pattern", ""));
                int group = Rules.integer(ex, "group", 1);
                Set<String> seen = new LinkedHashSet<>();
                Matcher m = p.matcher(raw);
                while (m.find()) seen.add(m.group(group));
                for (String id : seen) out.add(new OrderRef(id, null, null, null));
                break;
            }
            default:
                throw new IllegalArgumentException("Unknown order list format: " + format);
        }
        return out;
    }

    // ------------------------------------------------------------ order detail

    /** Reads one order's detail page. {@code ref} fills in anything the page doesn't show. */
    public Result readOrder(String raw, OrderRef ref, LocalDate fetchedAt) {
        Map<String, Object> ex = Rules.need(Rules.need(rules, "orderDetail"), "extract");
        String format = Rules.str(ex, "format", "json");
        Map<String, Object> orderFields = Rules.obj(ex, "order");
        if (orderFields == null) orderFields = Map.of();
        Map<String, Object> itemRules = Rules.need(ex, "items");

        String id; LocalDate date; String status; Long total; Long saved;
        List<Item> items;
        if (format.equals("json")) {
            Object root = Json.parse(raw);
            id = (String) jsonField(root, orderFields, "orderId", fetchedAt, "string");
            date = (LocalDate) jsonField(root, orderFields, "date", fetchedAt, "date");
            status = (String) jsonField(root, orderFields, "status", fetchedAt, "string");
            total = (Long) jsonField(root, orderFields, "total", fetchedAt, "money");
            saved = (Long) jsonField(root, orderFields, "saved", fetchedAt, "money");
            items = jsonItems(root, itemRules, fetchedAt);
        } else if (format.equals("text-lines")) {
            String text = raw.replace("\r\n", "\n").replace(' ', ' ');
            id = (String) textField(text, orderFields, "orderId", fetchedAt, "string");
            date = (LocalDate) textField(text, orderFields, "date", fetchedAt, "date");
            status = (String) textField(text, orderFields, "status", fetchedAt, "string");
            total = (Long) textField(text, orderFields, "total", fetchedAt, "money");
            saved = (Long) textField(text, orderFields, "saved", fetchedAt, "money");
            items = textItems(text, itemRules, fetchedAt);
        } else {
            throw new IllegalArgumentException("Unknown order detail format: " + format);
        }

        if (ref != null) {
            if (id == null) id = ref.orderId();
            if (date == null) date = ref.date();
            if (status == null) status = ref.status();
            if (total == null) total = ref.totalPence();
        }
        Order order = new Order(shop, id, date, status, total, saved, items);
        return new Result(order, check(order));
    }

    // ----------------------------------------------------------------- json

    private List<Object> records(Object root, String path) {
        Object r = Rules.path(root, path);
        if (r == null) return List.of();
        if (!(r instanceof List)) throw new IllegalArgumentException("'" + path + "' is not a list");
        @SuppressWarnings("unchecked") List<Object> l = (List<Object>) r;
        return l;
    }

    private Object jsonField(Object rec, Map<String, Object> fields, String name, LocalDate fetchedAt, String defType) {
        Object raw = fields.get(name);
        if (raw == null) return null;
        Map<String, Object> spec = withType(Rules.spec(raw, "path"), defType);
        Object v = spec.containsKey("path") ? Rules.path(rec, Rules.str(spec, "path", "")) : null;
        return Values.convert(v, spec, fetchedAt, null);
    }

    private List<Item> jsonItems(Object root, Map<String, Object> itemRules, LocalDate fetchedAt) {
        Map<String, Object> fields = Rules.need(itemRules, "fields");
        List<Item> out = new ArrayList<>();
        for (Object rec : records(root, Rules.str(itemRules, "records", "$"))) {
            Item it = item(
                    jsonField(rec, fields, "name", fetchedAt, "string"),
                    jsonField(rec, fields, "quantity", fetchedAt, "number"),
                    jsonField(rec, fields, "paid", fetchedAt, "money"),
                    jsonField(rec, fields, "saved", fetchedAt, "money"),
                    jsonField(rec, fields, "promo", fetchedAt, "string"));
            if (it != null) out.add(it);
        }
        return out;
    }

    // ----------------------------------------------------------- text lines

    private Object textField(String text, Map<String, Object> fields, String name, LocalDate fetchedAt, String defType) {
        Object raw = fields.get(name);
        if (raw == null) return null;
        Map<String, Object> spec = withType(Rules.spec(raw, "regex"), defType);
        if (spec.containsKey("const")) return Values.convert(null, spec, fetchedAt, null);
        Matcher m = Pattern.compile(Rules.str(spec, "regex", "")).matcher(text);
        if (!m.find()) return Values.convert(null, spec, fetchedAt, null);
        String v = m.group(Rules.integer(spec, "group", 1));
        String weekday = spec.containsKey("weekdayGroup") ? m.group(Rules.integer(spec, "weekdayGroup", 0)) : null;
        return Values.convert(v, spec, fetchedAt, weekday);
    }

    /**
     * Finds receipt lines by an anchor line (usually the price) and reads each field
     * from a fixed offset around it. Blank lines are dropped first.
     */
    private List<Item> textItems(String text, Map<String, Object> r, LocalDate fetchedAt) {
        List<String> lines = new ArrayList<>();
        for (String l : text.split("\n")) {
            String t = l.trim();
            if (!t.isEmpty()) lines.add(t);
        }
        int from = 0, to = lines.size();
        Map<String, Object> between = Rules.obj(r, "between");
        if (between != null) {
            int s = firstIndex(lines, Rules.list(between, "start"), 0);
            if (s >= 0) from = s + 1;
            int e = firstIndex(lines, Rules.list(between, "end"), from);
            if (e >= 0) to = e;
        }
        Pattern anchor = Pattern.compile(Rules.str(Rules.need(r, "anchor"), "regex", ""));
        Map<String, Object> fields = Rules.need(r, "fields");
        List<Object> skipIf = Rules.list(r, "skipIf");

        List<Item> out = new ArrayList<>();
        for (int a = from; a < to; a++) {
            if (!anchor.matcher(lines.get(a)).find()) continue;
            Object[] vals = new Object[5];
            String[] names = {"name", "quantity", "paid", "saved", "promo"};
            boolean ok = true;
            for (int k = 0; k < names.length && ok; k++) {
                Object raw = fields.get(names[k]);
                if (raw == null) continue;
                Map<String, Object> spec = Rules.spec(raw, "regex");
                spec = withType(spec, k == 1 ? "number" : (k == 2 || k == 3) ? "money" : "string");
                int idx = a + Rules.integer(spec, "offset", 0);
                boolean optional = Boolean.TRUE.equals(spec.get("optional"));
                String line = idx >= from && idx < to ? lines.get(idx) : null;
                String found = null;
                if (line != null) {
                    if (spec.containsKey("regex")) {
                        Matcher m = Pattern.compile(Rules.str(spec, "regex", "")).matcher(line);
                        if (m.find()) found = m.group(Rules.integer(spec, "group", 1));
                    } else {
                        found = line;
                    }
                }
                // An optional line only counts if it isn't really the next item's name,
                // which is the line just before the next anchor.
                if (found != null && optional && Boolean.TRUE.equals(spec.get("notBeforeAnchor"))
                        && idx + 1 < to && anchor.matcher(lines.get(idx + 1)).find()) {
                    found = null;
                }
                if (found == null && !optional && !spec.containsKey("default")) { ok = false; break; }
                vals[k] = Values.convert(found, spec, fetchedAt, null);
            }
            if (!ok || skipped(lines, a, from, to, skipIf)) continue;
            Item it = item(vals[0], vals[1], vals[2], vals[3], vals[4]);
            if (it != null) out.add(it);
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private boolean skipped(List<String> lines, int a, int from, int to, List<Object> skipIf) {
        if (skipIf == null) return false;
        for (Object o : skipIf) {
            Map<String, Object> s = (Map<String, Object>) o;
            int idx = a + Rules.integer(s, "offset", 0);
            if (idx < from || idx >= to) continue;
            String line = lines.get(idx);
            List<Object> eq = Rules.list(s, "equals");
            if (eq != null && eq.contains(line)) return true;
            String re = Rules.str(s, "regex", null);
            if (re != null && Pattern.compile(re).matcher(line).find()) return true;
        }
        return false;
    }

    private int firstIndex(List<String> lines, List<Object> starts, int from) {
        if (starts == null) return -1;
        for (int k = from; k < lines.size(); k++) {
            for (Object s : starts) if (lines.get(k).startsWith(s.toString())) return k;
        }
        return -1;
    }

    // ---------------------------------------------------------------- shared

    private static Map<String, Object> withType(Map<String, Object> spec, String defType) {
        if (spec.containsKey("type")) return spec;
        Map<String, Object> m = new java.util.LinkedHashMap<>(spec);
        m.put("type", defType);
        return m;
    }

    private static Item item(Object name, Object qty, Object paid, Object saved, Object promo) {
        if (name == null || paid == null) return null;
        BigDecimal q = qty == null ? BigDecimal.ONE : (BigDecimal) qty;
        if (q.signum() == 0) return null;
        return new Item((String) name, q, (Long) paid, (Long) saved, (String) promo);
    }

    /** Sanity checks from the rules. Any problem here is what a failure report is made of. */
    private List<String> check(Order o) {
        List<String> problems = new ArrayList<>();
        Map<String, Object> c = Rules.obj(rules, "checks");
        if (c == null) c = Map.of();
        int minItems = Rules.integer(c, "minItems", 1);
        if (o.items().size() < minItems) problems.add("found " + o.items().size() + " items, expected at least " + minItems);
        if (o.orderId() == null) problems.add("no order id");
        if (o.date() == null) problems.add("no date");
        if (o.totalPence() == null) problems.add("no total");
        Map<String, Object> vs = Rules.obj(c, "itemsVsTotal");
        if (vs != null && o.totalPence() != null && !o.items().isEmpty()) {
            long sum = 0;
            for (Item it : o.items()) sum += it.paidPence();
            long tol = Rules.integer(vs, "tolerancePence", 1000);
            if (Math.abs(sum - o.totalPence()) > tol) {
                problems.add("items add up to " + sum + "p but the total is " + o.totalPence() + "p");
            }
        }
        return problems;
    }
}
