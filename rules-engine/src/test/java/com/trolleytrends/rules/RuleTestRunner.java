package com.trolleytrends.rules;

import com.trolleytrends.rules.Model.OrderRef;
import com.trolleytrends.rules.Model.Result;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Checks every rules file against its saved fixtures, plus a few engine unit tests.
 * No test framework, so it runs anywhere with a JDK: see tools/test.sh.
 *
 * Usage: RuleTestRunner [repoRoot] [--update] [--shop name]
 */
public final class RuleTestRunner {
    private int passed, failed;
    private final List<String> failures = new ArrayList<>();

    public static void main(String[] args) throws IOException {
        Path root = Path.of(".");
        boolean update = false;
        String only = null;
        for (int k = 0; k < args.length; k++) {
            if (args[k].equals("--update")) update = true;
            else if (args[k].equals("--shop")) only = args[++k];
            else root = Path.of(args[k]);
        }
        RuleTestRunner r = new RuleTestRunner();
        r.unitTests();
        r.indexTest(root);
        r.fixtureTests(root, update, only);
        System.out.println();
        System.out.println(r.passed + " passed, " + r.failed + " failed");
        for (String f : r.failures) System.out.println("  FAIL " + f);
        System.exit(r.failed == 0 ? 0 : 1);
    }

    // ------------------------------------------------------------------ units

    private void unitTests() {
        LocalDate fetched = LocalDate.of(2026, 12, 4);
        eq("year from weekday, this year", LocalDate.of(2026, 11, 10),
                Values.inferYear(MonthDay.of(11, 10), "Tuesday", fetched));
        eq("year from weekday, last year", LocalDate.of(2025, 12, 29),
                Values.inferYear(MonthDay.of(12, 29), "Monday", fetched));
        eq("year from weekday, booked ahead", LocalDate.of(2026, 12, 22),
                Values.inferYear(MonthDay.of(12, 22), "Tuesday", fetched));
        eq("year without weekday", LocalDate.of(2025, 12, 29),
                Values.inferYear(MonthDay.of(12, 29), null, fetched));
        eq("pence from pounds text", 123450L, Values.pence("£1,234.50"));
        eq("pence from 79p", 79L, Values.pence("79p"));
        eq("pence rounds", 153L, Values.pence(new java.math.BigDecimal("1.525")));
        String j = "{\"a\":[1,2.50,\"x\\n\\u00a3\"],\"b\":{\"c\":null,\"d\":true}}";
        eq("json round trip", Json.write(Json.parse(j)), Json.write(Json.parse(Json.write(Json.parse(j)))));
        eq("json path into list", "2.50", String.valueOf(Rules.path(Json.parse(j), "a.1")));
    }

    private void eq(String name, Object want, Object got) {
        if (want.equals(got)) { passed++; System.out.println("ok   unit: " + name); }
        else fail("unit: " + name + ": wanted " + want + ", got " + got);
    }

    // ------------------------------------------------------------------ index

    private void indexTest(Path root) throws IOException {
        Map<String, Object> idx = Json.parseObject(read(root.resolve("rules/index.json")));
        for (Object o : Rules.list(idx, "shops")) {
            @SuppressWarnings("unchecked") Map<String, Object> s = (Map<String, Object>) o;
            String name = "index: " + s.get("shop");
            try {
                Engine e = Engine.load(read(root.resolve("rules").resolve(s.get("file").toString())));
                if (!e.shop().equals(s.get("shop"))) throw new IllegalStateException("shop name doesn't match its file");
                Object rv = e.rules().get("rulesVersion");
                if (!String.valueOf(rv).equals(String.valueOf(s.get("rulesVersion")))) {
                    throw new IllegalStateException("rulesVersion " + rv + " in the file but " + s.get("rulesVersion") + " in the index");
                }
                passed++;
                System.out.println("ok   " + name);
            } catch (RuntimeException ex) {
                fail(name + ": " + ex.getMessage());
            }
        }
    }

    // --------------------------------------------------------------- fixtures

    private void fixtureTests(Path root, boolean update, String only) throws IOException {
        Path fx = root.resolve("fixtures");
        List<Path> cases;
        try (Stream<Path> s = Files.walk(fx)) {
            cases = s.filter(p -> p.getFileName().toString().equals("case.json")).sorted().toList();
        }
        for (Path c : cases) {
            Path dir = c.getParent();
            String shop = dir.getParent().getFileName().toString();
            if (only != null && !only.equals(shop)) continue;
            String name = shop + "/" + dir.getFileName();
            try {
                Map<String, Object> spec = Json.parseObject(read(c));
                Engine engine = Engine.load(read(root.resolve("rules").resolve(shop + ".json")));
                String input = read(dir.resolve(spec.get("input").toString()));
                LocalDate fetched = LocalDate.parse(spec.get("fetchedAt").toString());
                Map<String, Object> got = new LinkedHashMap<>();
                if ("orderList".equals(spec.get("kind"))) {
                    List<Object> refs = new ArrayList<>();
                    for (OrderRef r : engine.readOrderList(input, fetched)) refs.add(r.toMap());
                    got.put("orders", refs);
                } else {
                    OrderRef ref = null;
                    Map<String, Object> rm = Rules.obj(spec, "ref");
                    if (rm != null) {
                        ref = new OrderRef(Rules.str(rm, "orderId", null),
                                rm.get("date") == null ? null : LocalDate.parse(rm.get("date").toString()),
                                Rules.str(rm, "status", null), null);
                    }
                    Result r = engine.readOrder(input, ref, fetched);
                    got.put("order", r.order().toMap());
                    got.put("problems", new ArrayList<Object>(r.problems()));
                }
                String gotText = Json.write(got) + "\n";
                Path exp = dir.resolve("expected.json");
                if (update || !Files.exists(exp)) {
                    Files.writeString(exp, gotText, StandardCharsets.UTF_8);
                    System.out.println("wrote " + name + "/expected.json");
                    passed++;
                    continue;
                }
                String want = Json.write(Json.parse(read(exp))) + "\n";
                if (want.equals(gotText)) {
                    passed++;
                    System.out.println("ok   " + name);
                } else {
                    fail(name + ": output differs from expected.json\n" + diff(want, gotText));
                }
            } catch (RuntimeException ex) {
                fail(name + ": " + ex);
            }
        }
    }

    private static String diff(String want, String got) {
        String[] a = want.split("\n"), b = got.split("\n");
        StringBuilder sb = new StringBuilder();
        int n = Math.max(a.length, b.length), shown = 0;
        for (int k = 0; k < n && shown < 12; k++) {
            String x = k < a.length ? a[k] : "", y = k < b.length ? b[k] : "";
            if (!x.equals(y)) {
                sb.append("      line ").append(k + 1).append(": want ").append(x.trim())
                  .append("\n               got  ").append(y.trim()).append('\n');
                shown++;
            }
        }
        return sb.toString();
    }

    private void fail(String msg) {
        failed++;
        failures.add(msg);
        System.out.println("FAIL " + msg);
    }

    private static String read(Path p) throws IOException {
        return Files.readString(p, StandardCharsets.UTF_8);
    }
}
