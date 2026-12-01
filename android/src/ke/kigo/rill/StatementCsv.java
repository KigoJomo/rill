package ke.kigo.rill;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Reads the app's normalized bank export format. */
final class StatementCsv {
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");
    private static final Pattern DATE = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");
    private static final Pattern MONEY = Pattern.compile("[+-]?[0-9]+(?:\\.[0-9]{1,2})?");
    private static final String[] HEADER = {"date", "reference", "description", "amount", "kind", "fee"};

    private StatementCsv() {}

    static List<Entry> parse(String source, String csv) {
        if (source == null || source.isBlank() || source.length() > 30
                || source.equalsIgnoreCase("M-PESA") || source.equalsIgnoreCase("Cash")) {
            throw invalid(1, "choose the bank this statement is from");
        }
        if (csv == null) {
            throw invalid(1, "missing CSV data");
        }
        CsvReader reader = new CsvReader(csv);
        Row header = reader.next();
        if (header == null) {
            throw invalid(1, "missing CSV header");
        }
        int columns = header.fields().size();
        if (columns < 4 || columns > HEADER.length) {
            throw invalid(header.line(), "expected date,reference,description,amount[,kind[,fee]]");
        }
        for (int i = 0; i < columns; i++) {
            if (!HEADER[i].equalsIgnoreCase(header.fields().get(i).trim())) {
                throw invalid(header.line(), "expected column " + (i + 1) + " to be " + HEADER[i]);
            }
        }

        List<Entry> entries = new ArrayList<>();
        for (Row row = reader.next(); row != null; row = reader.next()) {
            List<String> fields = row.fields();
            if (fields.size() == 1 && fields.get(0).trim().isEmpty()) {
                continue;
            }
            if (fields.size() != columns) {
                throw invalid(row.line(), "expected " + columns + " fields");
            }
            entries.add(parseEntry(source, row));
        }
        return entries;
    }

    private static Entry parseEntry(String source, Row row) {
        List<String> fields = row.fields();
        String date = fields.get(0).trim();
        String reference = fields.get(1).trim();
        String merchant = fields.get(2).trim();
        if (reference.isEmpty() || merchant.isEmpty()) {
            throw invalid(row.line(), "reference and description are required");
        }
        if (!DATE.matcher(date).matches()) {
            throw invalid(row.line(), "date must be YYYY-MM-DD");
        }
        long time;
        try {
            time = LocalDate.parse(date).atTime(12, 0).atZone(NAIROBI).toInstant().toEpochMilli();
        } catch (DateTimeParseException ex) {
            throw invalid(row.line(), "invalid calendar date");
        }

        long amount = parseMoney(fields.get(3), row.line(), "amount");
        if (amount == 0 || amount == Long.MIN_VALUE) {
            throw invalid(row.line(), "amount must be nonzero and within range");
        }
        String kind = fields.size() > 4 ? fields.get(4).trim().toLowerCase(Locale.ROOT) : "";
        if (kind.isEmpty()) {
            kind = amount < 0 ? "expense" : "income";
        }
        switch (kind) {
            case "expense", "income", "transfer", "cash", "reversal", "investment", "withdrawal", "loan", "repayment" -> {}
            default -> throw invalid(row.line(), "unknown transaction kind");
        }
        if (("expense".equals(kind) && amount > 0) || ("income".equals(kind) && amount < 0)) {
            throw invalid(row.line(), "an expense needs a negative amount and income needs a positive amount");
        }

        long fee = 0;
        if (fields.size() > 5 && !fields.get(5).trim().isEmpty()) {
            fee = parseMoney(fields.get(5), row.line(), "fee");
            if (fee < 0) {
                throw invalid(row.line(), "fee must be unsigned");
            }
        }
        return new Entry(source, reference, time, merchant, Math.abs(amount), fee, kind,
                Categories.guess(merchant, kind));
    }

    private static long parseMoney(String value, int line, String field) {
        String amount = value.trim();
        if (!MONEY.matcher(amount).matches()) {
            throw invalid(line, field + " must be a KES decimal with up to two decimal places");
        }
        try {
            return new BigDecimal(amount).movePointRight(2).longValueExact();
        } catch (ArithmeticException ex) {
            throw invalid(line, field + " is out of range");
        }
    }

    private static IllegalArgumentException invalid(int line, String message) {
        return new IllegalArgumentException("Line " + line + ": " + message);
    }

    private record Row(int line, List<String> fields) {}

    private static final class CsvReader {
        private final String csv;
        private int position;
        private int line = 1;

        CsvReader(String csv) {
            this.csv = csv;
            if (at('\uFEFF')) {
                position++;
            }
        }

        Row next() {
            if (position == csv.length()) {
                return null;
            }
            int startLine = line;
            List<String> fields = new ArrayList<>();
            while (true) {
                fields.add(at('"') ? readQuotedField() : readField());
                if (!at(',')) {
                    break;
                }
                position++;
            }
            if (atLineEnd()) {
                readLineEnd();
            }
            return new Row(startLine, fields);
        }

        private String readField() {
            int start = position;
            while (position < csv.length() && !at(',') && !atLineEnd()) {
                if (at('"')) {
                    throw invalid(line, "unexpected quote in unquoted field");
                }
                position++;
            }
            return csv.substring(start, position);
        }

        private String readQuotedField() {
            int quoteLine = line;
            position++;
            StringBuilder field = new StringBuilder();
            while (position < csv.length()) {
                if (atLineEnd()) {
                    readLineEnd();
                    field.append('\n');
                    continue;
                }
                char current = csv.charAt(position++);
                if (current != '"') {
                    field.append(current);
                } else if (at('"')) {
                    position++;
                    field.append('"');
                } else {
                    if (position < csv.length() && !at(',') && !atLineEnd()) {
                        throw invalid(line, "expected comma or line break after quoted field");
                    }
                    return field.toString();
                }
            }
            throw invalid(quoteLine, "quoted field is not closed");
        }

        private boolean at(char character) {
            return position < csv.length() && csv.charAt(position) == character;
        }

        private boolean atLineEnd() {
            return at('\r') || at('\n');
        }

        private void readLineEnd() {
            if (csv.charAt(position++) == '\r' && at('\n')) {
                position++;
            }
            line++;
        }
    }
}
