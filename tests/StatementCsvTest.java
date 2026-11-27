package ke.kigo.rill;

import java.time.Instant;
import java.util.List;

public final class StatementCsvTest {
    private static final String HEADER = "date,reference,description,amount";

    public static void main(String[] args) {
        List<Entry> entries = StatementCsv.parse("Equity",
                "\uFEFF" + HEADER + ",kind,fee\r\n"
                + "2026-11-23,EQUITY-001,\"Naivas, \"\"Westlands\"\"\r\nTill\",-13.32,,1.04\r\n"
                + "\r\n"
                + "2026-11-24,EQUITY-002,Own wallet,-20,transfer,\r\n"
                + "2026-11-25,EQUITY-003,Salary,+20000.00,,");
        check(entries.size() == 3, "three records");
        Entry first = entries.get(0);
        check(first.source().equals("Equity") && first.reference().equals("EQUITY-001"),
                "source and stable bank reference");
        check(first.time() == Instant.parse("2026-11-23T09:00:00Z").toEpochMilli(), "Nairobi noon");
        check(first.merchant().equals("Naivas, \"Westlands\"\nTill"), "quoted fields and line endings");
        check(first.cents() == 1332 && first.feeCents() == 104 && first.kind().equals("expense"),
                "debit amount and fee in cents");
        check(first.category().equals(Categories.guess(first.merchant(), first.kind())), "categorization");
        check(entries.get(1).kind().equals("transfer") && entries.get(1).feeCents() == 0, "explicit kind");
        check(entries.get(2).kind().equals("income"), "credit inferred from sign");

        for (String source : List.of("I&M", "SBM", "KCB")) {
            check(StatementCsv.parse(source, HEADER + "\r2026-11-23,1,Café,13").get(0).source().equals(source),
                    "supported bank " + source);
        }
        check(StatementCsv.parse("SBM", HEADER).isEmpty(), "header-only file");
        check(StatementCsv.parse("KCB", HEADER + ",kind\n2026-11-23,1,ATM,-30,cash").get(0).kind().equals("cash"),
                "header with kind only");
        expectError("M-PESA", HEADER, 1);
        expectError("SBM", "not a header\n", 1);
        expectError("SBM", HEADER + "\n2026-11-31,1,Groceries,-12", 2);
        expectError("SBM", HEADER + "\n2026-11-23,,Groceries,-12", 2);
        expectError("SBM", HEADER + "\n2026-11-23,1,Groceries,1.234", 2);
        expectError("SBM", HEADER + "\n2026-11-23,1,Groceries,92233720368547758.08", 2);
        expectError("SBM", HEADER + "\n2026-11-23,1,Groceries,-92233720368547758.08", 2);
        expectError("SBM", HEADER + "\n2026-11-23,1,Groceries,0", 2);
        expectError("SBM", HEADER + "\n2026-11-23,1,\"Groceries,-12", 2);
        expectError("SBM", HEADER + "\n2026-11-23,1,\"Groceries\"extra,-12", 2);
        expectError("SBM", HEADER + "\n2026-11-23,1,Grocer\"ies,-12", 2);
        expectError("SBM", HEADER + "\n2026-11-23,1,\"Wide\nline\",-1\n2026-11-24,2,Café,-1,extra", 4);
        expectError("SBM", HEADER + ",kind,fee\n2026-11-23,1,Groceries,-12,expense,-1", 2);
        expectError("SBM", HEADER + ",kind\n2026-11-23,1,Groceries,-12,bogus", 2);
        expectError("SBM", HEADER + ",kind\n2026-11-23,1,Groceries,12,expense", 2);
        expectError("SBM", HEADER + ",kind\n2026-11-23,1,Salary,-12,income", 2);
        System.out.println("StatementCsvTest passed");
    }

    private static void expectError(String source, String csv, int line) {
        try {
            StatementCsv.parse(source, csv);
            throw new AssertionError("expected a CSV error on line " + line);
        } catch (IllegalArgumentException ex) {
            check(ex.getMessage().startsWith("Line " + line + ": "), ex.getMessage());
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
