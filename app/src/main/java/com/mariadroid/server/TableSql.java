package com.mariadroid.server;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * টেবিল ম্যানেজারের SQL ও CSV। Android-এর উপর নির্ভরশীল নয়।
 * সব মান HEX আকারে আনা-নেওয়া হয়, তাই কোট, নতুন লাইন বা বাংলা লেখায় কিছু ভাঙে না।
 */
final class TableSql {
    static final class Column {
        final String name, type, columnType;
        final boolean nullable, hasDefault, auto, generated;

        Column(String name, String type, String columnType, boolean nullable,
               boolean hasDefault, boolean auto, boolean generated) {
            this.name = name;
            this.type = type.toLowerCase(java.util.Locale.ROOT);
            this.columnType = columnType;
            this.nullable = nullable;
            this.hasDefault = hasDefault;
            this.auto = auto;
            this.generated = generated;
        }

        boolean binary() {
            return type.endsWith("blob") || type.endsWith("binary") || type.contains("geometry")
                    || type.endsWith("point") || type.endsWith("linestring") || type.endsWith("polygon")
                    || type.equals("vector");
        }
        boolean bit() { return type.equals("bit"); }
        boolean exactNumber() { return type.endsWith("int") || type.equals("decimal") || type.equals("year"); }
        boolean approximate() { return type.equals("float") || type.equals("double"); }
    }

    static String hex(String s) {
        StringBuilder b = new StringBuilder();
        for (byte x : s.getBytes(StandardCharsets.UTF_8)) {
            b.append(Character.forDigit((x >> 4) & 15, 16)).append(Character.forDigit(x & 15, 16));
        }
        return b.toString();
    }

    static byte[] unhex(String h) {
        byte[] out = new byte[h.length() / 2];
        for (int i = 0; i < out.length; i++) out[i] = (byte) Integer.parseInt(h.substring(i * 2, i * 2 + 2), 16);
        return out;
    }

    /** যেকোনো লেখাকে নিরাপদ SQL মান বানায়। */
    static String text(String s) { return "CONVERT(X'" + hex(s) + "' USING utf8mb4)"; }

    /** SELECT-এর একটি কলাম: 'N' মানে NULL, নাহলে 'V' + HEX। limit > 0 হলে লম্বা লেখা ছাঁটা হয়। */
    static String select(Column c, int limit) {
        String id = Sql.id(c.name);
        String value = c.binary() ? id : "CONVERT(" + (c.bit() ? id + "+0" : id) + " USING utf8mb4)";
        if (limit > 0) value = "LEFT(" + value + "," + limit + ")";
        return "IF(" + id + " IS NULL,'N',CONCAT('V',HEX(" + value + ")))";
    }

    /** ফলাফলের ঘর খোলা। বাইনারি মান 0x... আকারে থাকে। */
    static String decode(Column c, String cell) {
        if (cell.equals("N")) return null;
        String h = cell.substring(1);
        return c.binary() ? "0x" + h : new String(unhex(h), StandardCharsets.UTF_8);
    }

    static String literal(Column c, String value) {
        if (value == null) return "NULL";
        if (c.binary() && value.matches("0x([0-9A-Fa-f]{2})*")) return "X'" + value.substring(2) + "'";
        if (c.bit()) {
            if (!value.matches("[0-9]{1,20}")) throw new IllegalArgumentException(c.name + ": " + value);
            return value;
        }
        return text(value);
    }

    /** একটি সারি চিনতে WHERE-এর অংশ। keyed = প্রাইমারি/ইউনিক কী আছে। */
    static String match(Column c, String value, boolean keyed) {
        String id = Sql.id(c.name);
        if (value == null) return id + " IS NULL";
        if (c.binary()) return id + "=" + literal(c, value);
        if (c.bit()) return id + "+0=" + literal(c, value);
        if (keyed && c.exactNumber() && value.matches("-?[0-9]+(\\.[0-9]+)?")) return id + "=" + value;
        if (keyed && !c.approximate()) return id + "=" + text(value);
        return "CAST(CONVERT(" + id + " USING utf8mb4) AS BINARY)=X'" + hex(value) + "'";
    }

    /** column null হলে সব (বাইনারি ছাড়া) কলামে খোঁজা। */
    static String search(List<Column> columns, String column, String term) {
        if (term.isEmpty()) return "";
        List<String> parts = new ArrayList<>();
        for (Column c : columns)
            if (column == null ? !c.binary() : c.name.equals(column))
                parts.add("CONVERT(" + Sql.id(c.name) + " USING utf8mb4) LIKE CONCAT('%'," + text(term) + ",'%')");
        return parts.isEmpty() ? "" : " WHERE (" + String.join(" OR ", parts) + ")";
    }

    // ---------- CSV ----------
    /** NULL লেখা হয় কোট ছাড়া \N হিসেবে (MySQL-এর প্রচলিত নিয়ম)। */
    static void writeCsv(Writer out, List<String> row) throws IOException {
        for (int i = 0; i < row.size(); i++) {
            if (i > 0) out.write(',');
            String v = row.get(i);
            if (v == null) out.write("\\N");
            else if (v.isEmpty() || v.equals("\\N") || v.indexOf(',') >= 0 || v.indexOf('"') >= 0
                    || v.indexOf('\n') >= 0 || v.indexOf('\r') >= 0)
                out.write('"' + v.replace("\"", "\"\"") + '"');
            else out.write(v);
        }
        out.write("\r\n");
    }

    /** পরের সারি; ফাইল শেষ হলে null। in অবশ্যই mark() সমর্থন করবে। */
    static List<String> readCsv(Reader in) throws IOException {
        int c = in.read();
        if (c < 0) return null;
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false, inside = false;
        while (true) {
            if (inside) {
                if (c < 0) throw new IOException("CSV: unclosed quote");
                if (c == '"') {
                    in.mark(1);
                    if (in.read() == '"') field.append('"');
                    else { in.reset(); inside = false; }
                } else field.append((char) c);
            } else if (c == '"' && field.length() == 0 && !quoted) {
                quoted = inside = true;
            } else if (c == ',' || c == '\n' || c < 0) {
                String v = field.toString();
                row.add(!quoted && v.equals("\\N") ? null : v);
                if (c != ',') return row;
                field.setLength(0);
                quoted = false;
            } else if (c != '\r') {
                field.append((char) c);
            }
            c = in.read();
        }
    }
}
