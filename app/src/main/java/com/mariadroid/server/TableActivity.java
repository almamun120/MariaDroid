package com.mariadroid.server;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** নিজস্ব টেবিল ম্যানেজার। */
public class TableActivity extends Activity {
    private static final int CSV_OUT = 1, CSV_IN = 2, SQL_OUT = 3, PAGE = 50;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final String[] TYPES = {"INT", "BIGINT", "VARCHAR(100)", "VARCHAR(255)", "TEXT", "LONGTEXT",
            "DECIMAL(10,2)", "DOUBLE", "DATE", "DATETIME", "TIMESTAMP", "BOOLEAN", "BLOB"};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Server server;
    private LinearLayout content;
    private TextView title;

    private String db, table, filterColumn, filter = "", sortColumn;
    private boolean view, structure, sortDesc;
    private long offset;
    private int generation; // পুরোনো অনুরোধের ফলাফল বাদ দিতে

    private static final class Meta {
        final List<TableSql.Column> columns = new ArrayList<>();
        final List<String> key = new ArrayList<>();
    }

    private interface Job<T> { T run() throws Exception; }
    private interface Done<T> { void accept(T value); }

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(MainActivity.localized(base));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        server = Server.get(this);
        db = getIntent().getStringExtra("db");
        if (state != null) {
            table = state.getString("table");
            view = state.getBoolean("view");
        }
        LinearLayout root = column();
        root.setPadding(dp(8), dp(8), dp(8), dp(8));
        LinearLayout top = new LinearLayout(this);
        button(top, "←", this::onBackPressed);
        title = text(top, "", 18);
        title.setPadding(dp(8), 0, 0, 0);
        root.addView(top);
        content = column();
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        refresh();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("table", table);
        out.putBoolean("view", view);
    }

    @Override public void onBackPressed() {
        if (table == null) { finish(); return; }
        table = null;
        refresh();
    }

    private void refresh() {
        generation++;
        content.removeAllViews();
        title.setText(table == null ? db : db + " › " + table);
        if (!server.isRunning()) { text(content, L.t("ডাটাবেস দেখতে সার্ভার চালু করুন"), 15); return; }
        if (table == null) tableList();
        else if (structure) structurePage();
        else dataPage();
    }

    private void open(String name, boolean isView) {
        table = name;
        view = isView;
        structure = false;
        offset = 0;
        sortColumn = filterColumn = null;
        sortDesc = false;
        filter = "";
        refresh();
    }

    // ---------- টেবিলের তালিকা ----------
    private void tableList() {
        int current = generation;
        button(content, L.t("+ নতুন টেবিল"), this::createTableDialog);
        run(() -> rows("SELECT HEX(TABLE_NAME), TABLE_TYPE, IFNULL(TABLE_ROWS,0) FROM information_schema.TABLES "
                + "WHERE TABLE_SCHEMA=" + TableSql.text(db) + " ORDER BY TABLE_NAME"), list -> {
            if (current != generation) return;
            if (list.isEmpty()) text(content, L.t("কোনো টেবিল নেই"), 15);
            for (String[] r : list) {
                String name = unhexText(r[0]);
                boolean isView = r[1].contains("VIEW");
                button(content, (isView ? "👁 " : "▦ ") + name + (isView ? "" : "  (~" + r[2] + ")"),
                        () -> open(name, isView));
            }
        });
    }

    private void createTableDialog() {
        LinearLayout form = column();
        EditText name = field(form, L.t("টেবিলের নাম"), "");
        LinearLayout list = column();
        form.addView(list);
        List<EditText> names = new ArrayList<>();
        List<Spinner> types = new ArrayList<>();
        List<CheckBox[]> flags = new ArrayList<>();
        Runnable add = () -> {
            boolean first = names.isEmpty();
            EditText n = field(list, L.t("কলামের নাম"), first ? "id" : "");
            Spinner type = spinner(list, TYPES);
            LinearLayout row = new LinearLayout(this);
            CheckBox[] f = {check(row, "NOT NULL", first), check(row, "PK", first), check(row, "AUTO", first)};
            list.addView(row);
            names.add(n);
            types.add(type);
            flags.add(f);
        };
        add.run();
        button(form, L.t("+ আরেকটি কলাম"), add);
        dialog(L.t("+ নতুন টেবিল"), form, L.t("তৈরি করুন"), () -> {
            List<String> defs = new ArrayList<>(), primary = new ArrayList<>();
            for (int i = 0; i < names.size(); i++) {
                String n = value(names.get(i));
                if (n.isEmpty()) continue;
                CheckBox[] f = flags.get(i);
                defs.add(Sql.id(n) + " " + types.get(i).getSelectedItem() + (f[0].isChecked() ? " NOT NULL" : "")
                        + (f[2].isChecked() ? " AUTO_INCREMENT" : ""));
                if (f[1].isChecked()) primary.add(Sql.id(n));
            }
            if (value(name).isEmpty() || defs.isEmpty()) { toast(L.t("খালি রাখা যাবে না")); return; }
            if (!primary.isEmpty()) defs.add("PRIMARY KEY (" + String.join(",", primary) + ")");
            change("CREATE TABLE " + Sql.id(db) + "." + Sql.id(value(name)) + " (" + String.join(", ", defs) + ")");
        });
    }

    // ---------- ডাটা ----------
    private String full() { return Sql.id(db) + "." + Sql.id(table); }

    private void tabs() {
        LinearLayout row = new LinearLayout(this);
        button(row, L.t("ডাটা"), () -> { structure = false; refresh(); });
        button(row, L.t("গঠন"), () -> { structure = true; refresh(); });
        button(row, L.t("⋮ আরও"), this::tableMenu);
        content.addView(row);
    }

    private void dataPage() {
        tabs();
        int current = generation;
        run(() -> {
            Meta m = meta();
            String where = TableSql.search(m.columns, filterColumn, filter);
            long total = Long.parseLong(rows("SELECT COUNT(*) FROM " + full() + where).get(0)[0]);
            List<String> select = new ArrayList<>();
            // কী না থাকলে সারি চিনতে পুরো মান লাগে, থাকলে লম্বা লেখা ছেঁটে আনা হয়
            for (TableSql.Column c : m.columns)
                select.add(TableSql.select(c, m.key.isEmpty() || m.key.contains(c.name) ? 0 : 80));
            String order = sortColumn == null ? "" : " ORDER BY " + Sql.id(sortColumn) + (sortDesc ? " DESC" : "");
            List<String[]> data = rows("SELECT " + String.join(",", select) + " FROM " + full() + where + order
                    + " LIMIT " + offset + "," + PAGE);
            return new Object[]{m, total, data};
        }, result -> {
            if (current != generation) return;
            Meta m = (Meta) result[0];
            long total = (Long) result[1];
            @SuppressWarnings("unchecked") List<String[]> data = (List<String[]>) result[2];
            showData(m, total, data);
        });
    }

    private void showData(Meta m, long total, List<String[]> data) {
        LinearLayout actions = new LinearLayout(this);
        if (!view) button(actions, L.t("+ সারি"), () -> rowForm(m, null, null));
        button(actions, filter.isEmpty() ? L.t("🔍 খুঁজুন") : "🔍 " + filter, () -> searchDialog(m));
        if (!filter.isEmpty()) button(actions, "✖", () -> { filter = ""; offset = 0; refresh(); });
        content.addView(actions);

        text(content, (total == 0 ? 0 : offset + 1) + "–" + (offset + data.size()) + " / " + total, 13);
        TableLayout grid = new TableLayout(this);
        TableRow header = new TableRow(this);
        for (TableSql.Column c : m.columns) {
            String mark = m.key.contains(c.name) ? "🔑 " : "";
            String arrow = c.name.equals(sortColumn) ? (sortDesc ? " ▼" : " ▲") : "";
            TextView h = cell(header, mark + c.name + arrow);
            h.setTypeface(Typeface.DEFAULT_BOLD);
            h.setOnClickListener(v -> {
                sortDesc = c.name.equals(sortColumn) && !sortDesc;
                sortColumn = c.name;
                offset = 0;
                refresh();
            });
        }
        grid.addView(header);
        int line = 0;
        for (String[] r : data) {
            TableRow row = new TableRow(this);
            row.setBackgroundColor(line++ % 2 == 0 ? 0x14000000 : 0);
            String[] values = new String[m.columns.size()];
            for (int i = 0; i < values.length; i++) {
                values[i] = TableSql.decode(m.columns.get(i), r[i]);
                String shown = values[i] == null ? "NULL" : values[i].replace('\n', ' ');
                if (shown.length() > 40) shown = shown.substring(0, 40) + "…";
                TextView t = cell(row, shown);
                if (values[i] == null) t.setTextColor(0xFF888888);
                t.setOnClickListener(v -> rowMenu(m, values));
            }
            grid.addView(row);
        }
        HorizontalScrollView h = new HorizontalScrollView(this);
        h.addView(grid);
        content.addView(h);

        LinearLayout pages = new LinearLayout(this);
        if (offset > 0) button(pages, L.t("◀ আগের"), () -> { offset = Math.max(0, offset - PAGE); refresh(); });
        if (offset + PAGE < total) button(pages, L.t("পরের ▶"), () -> { offset += PAGE; refresh(); });
        content.addView(pages);
    }

    private void searchDialog(Meta m) {
        LinearLayout form = column();
        String[] names = new String[m.columns.size() + 1];
        names[0] = L.t("সব কলাম");
        for (int i = 0; i < m.columns.size(); i++) names[i + 1] = m.columns.get(i).name;
        Spinner where = spinner(form, names);
        EditText term = field(form, L.t("যে লেখাটি খুঁজবেন"), filter);
        dialog(L.t("🔍 খুঁজুন"), form, L.t("ঠিক আছে"), () -> {
            int i = where.getSelectedItemPosition();
            filterColumn = i == 0 ? null : names[i];
            filter = term.getText().toString();
            offset = 0;
            refresh();
        });
    }

    private String condition(Meta m, String[] values) {
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < m.columns.size(); i++) {
            TableSql.Column c = m.columns.get(i);
            if (m.key.isEmpty() || m.key.contains(c.name))
                parts.add(TableSql.match(c, values[i], !m.key.isEmpty()));
        }
        return " WHERE " + String.join(" AND ", parts) + " LIMIT 1";
    }

    private void rowMenu(Meta m, String[] values) {
        String where = condition(m, values);
        // সম্পাদনার আগে পুরো সারিটি আবার আনা হয়
        run(() -> {
            List<String> select = new ArrayList<>();
            for (TableSql.Column c : m.columns) select.add(TableSql.select(c, 0));
            List<String[]> found = rows("SELECT " + String.join(",", select) + " FROM " + full() + where);
            if (found.isEmpty()) throw new IOException(L.t("সারিটি পাওয়া যায়নি"));
            String[] all = new String[m.columns.size()];
            for (int i = 0; i < all.length; i++) all[i] = TableSql.decode(m.columns.get(i), found.get(0)[i]);
            return all;
        }, all -> {
            StringBuilder details = new StringBuilder();
            for (int i = 0; i < all.length; i++)
                details.append(m.columns.get(i).name).append(": ")
                        .append(all[i] == null ? "NULL" : all[i]).append("\n\n");
            TextView t = new TextView(this);
            t.setText(details);
            t.setTextIsSelectable(true);
            t.setPadding(dp(16), dp(8), dp(16), dp(8));
            ScrollView s = new ScrollView(this);
            s.addView(t);
            AlertDialog.Builder b = new AlertDialog.Builder(this).setView(s)
                    .setNegativeButton(L.t("বাতিল"), null);
            if (!view) {
                b.setPositiveButton(L.t("✎ সম্পাদনা"), (d, w) -> rowForm(m, all, where));
                b.setNeutralButton(L.t("ডিলিট"), (d, w) -> confirm(L.t("এই সারিটি ডিলিট করবেন?"),
                        () -> change("DELETE FROM " + full() + where)));
            }
            b.show();
        });
    }

    /** old null হলে নতুন সারি। */
    private void rowForm(Meta m, String[] old, String where) {
        LinearLayout form = column();
        int n = m.columns.size();
        EditText[] inputs = new EditText[n];
        CheckBox[] nulls = new CheckBox[n], defaults = new CheckBox[n];
        for (int i = 0; i < n; i++) {
            TableSql.Column c = m.columns.get(i);
            if (c.generated) continue;
            String value = old == null ? "" : old[i];
            text(form, c.name + "  (" + c.columnType + ")", 13);
            if (c.binary()) { text(form, L.t("বাইনারি ডাটা এখানে সম্পাদনা করা যায় না"), 12); continue; }
            EditText e = new EditText(this);
            e.setText(value == null ? "" : value);
            form.addView(e);
            inputs[i] = e;
            LinearLayout row = new LinearLayout(this);
            if (c.nullable) nulls[i] = check(row, "NULL", old != null && value == null);
            if (old == null && (c.hasDefault || c.auto)) defaults[i] = check(row, "DEFAULT", true);
            form.addView(row);
            final int index = i;
            // কিছু লিখলে NULL/DEFAULT টিক উঠে যায়
            e.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int count) { }
                public void onTextChanged(CharSequence s, int a, int b, int count) {
                    if (nulls[index] != null) nulls[index].setChecked(false);
                    if (defaults[index] != null) defaults[index].setChecked(false);
                }
                public void afterTextChanged(android.text.Editable s) { }
            });
        }
        dialog(old == null ? L.t("+ সারি") : L.t("✎ সম্পাদনা"), form, L.t("সেভ করুন"), () -> {
            List<String> names = new ArrayList<>(), values = new ArrayList<>(), sets = new ArrayList<>();
            try {
                for (int i = 0; i < n; i++) {
                    if (inputs[i] == null || (defaults[i] != null && defaults[i].isChecked())) continue;
                    TableSql.Column c = m.columns.get(i);
                    String v = nulls[i] != null && nulls[i].isChecked() ? null : inputs[i].getText().toString();
                    if (old != null) {
                        if (Objects.equals(v, old[i])) continue; // শুধু বদলানো ঘর
                        sets.add(Sql.id(c.name) + "=" + TableSql.literal(c, v));
                    } else {
                        names.add(Sql.id(c.name));
                        values.add(TableSql.literal(c, v));
                    }
                }
            } catch (IllegalArgumentException e) {
                error(e.getMessage());
                return;
            }
            if (old == null)
                change("INSERT INTO " + full() + " (" + String.join(",", names) + ") VALUES ("
                        + String.join(",", values) + ")");
            else if (!sets.isEmpty())
                change("UPDATE " + full() + " SET " + String.join(",", sets) + where);
        });
    }

    // ---------- গঠন ----------
    private void structurePage() {
        tabs();
        int current = generation;
        run(() -> {
            Meta m = meta();
            List<String[]> indexes = rows("SELECT HEX(INDEX_NAME), NON_UNIQUE, "
                    + "HEX(GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX)) FROM information_schema.STATISTICS "
                    + "WHERE TABLE_SCHEMA=" + TableSql.text(db) + " AND TABLE_NAME=" + TableSql.text(table)
                    + " GROUP BY INDEX_NAME, NON_UNIQUE");
            return new Object[]{m, indexes};
        }, result -> {
            if (current != generation) return;
            Meta m = (Meta) result[0];
            @SuppressWarnings("unchecked") List<String[]> indexes = (List<String[]>) result[1];
            text(content, L.t("কলাম"), 18);
            for (TableSql.Column c : m.columns) {
                String label = (m.key.contains(c.name) ? "🔑 " : "") + c.name + " — " + c.columnType
                        + (c.nullable ? "" : " NOT NULL") + (c.auto ? " AUTO_INCREMENT" : "");
                button(content, label, () -> { if (!view) columnMenu(c.name); });
            }
            if (view) return;
            button(content, L.t("+ কলাম যোগ"), this::addColumnDialog);
            text(content, L.t("ইনডেক্স"), 18);
            for (String[] r : indexes) {
                String name = unhexText(r[0]);
                String kind = name.equals("PRIMARY") ? "PRIMARY" : r[1].equals("0") ? "UNIQUE" : "INDEX";
                button(content, kind + " " + name + " (" + unhexText(r[2]) + ")", () ->
                        confirm(L.t("ইনডেক্সটি মুছবেন?") + " " + name, () -> change("ALTER TABLE " + full()
                                + (name.equals("PRIMARY") ? " DROP PRIMARY KEY" : " DROP INDEX " + Sql.id(name)))));
            }
            button(content, L.t("+ ইনডেক্স যোগ"), () -> addIndexDialog(m));
        });
    }

    private void addColumnDialog() {
        LinearLayout form = column();
        EditText name = field(form, L.t("কলামের নাম"), "");
        Spinner type = spinner(form, TYPES);
        CheckBox notNull = check(form, "NOT NULL", false);
        EditText def = field(form, L.t("ডিফল্ট মান (খালি = নেই)"), "");
        dialog(L.t("+ কলাম যোগ"), form, L.t("তৈরি করুন"), () -> {
            if (value(name).isEmpty()) { toast(L.t("খালি রাখা যাবে না")); return; }
            change("ALTER TABLE " + full() + " ADD COLUMN " + Sql.id(value(name)) + " " + type.getSelectedItem()
                    + (notNull.isChecked() ? " NOT NULL" : "")
                    + (value(def).isEmpty() ? "" : " DEFAULT " + TableSql.text(value(def))));
        });
    }

    private void columnMenu(String name) {
        String[] items = {L.t("নাম বদলান"), L.t("সংজ্ঞা বদলান"), L.t("ডিলিট")};
        new AlertDialog.Builder(this).setTitle(name).setItems(items, (d, which) -> {
            if (which == 0) prompt(L.t("নতুন নাম"), name, v -> change(
                    "ALTER TABLE " + full() + " RENAME COLUMN " + Sql.id(name) + " TO " + Sql.id(v)));
            if (which == 1) run(() -> definition(name), old -> prompt(L.t("সংজ্ঞা বদলান"), old,
                    v -> change("ALTER TABLE " + full() + " MODIFY COLUMN " + Sql.id(name) + " " + v)));
            if (which == 2) confirm(name + L.t(" ডিলিট করবেন?"),
                    () -> change("ALTER TABLE " + full() + " DROP COLUMN " + Sql.id(name)));
        }).show();
    }

    /** SHOW CREATE TABLE থেকে কলামের বর্তমান পূর্ণ সংজ্ঞা, যাতে কোনো বৈশিষ্ট্য হারিয়ে না যায়। */
    private String definition(String name) throws Exception {
        String start = Sql.id(name) + " ";
        for (String line : createStatement().split("\n")) {
            String t = line.trim();
            if (t.startsWith(start)) return t.substring(start.length()).replaceAll(",$", "");
        }
        throw new IOException(L.t("সংজ্ঞা পাওয়া যায়নি"));
    }

    private String createStatement() throws Exception {
        // --batch ফলাফলে নতুন লাইন \n হিসেবে আসে
        String raw = rows("SHOW CREATE TABLE " + full()).get(0)[1];
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\\' && i + 1 < raw.length()) {
                char next = raw.charAt(++i);
                b.append(next == 'n' ? '\n' : next == 't' ? '\t' : next == '0' ? '\0' : next);
            } else b.append(c);
        }
        return b.toString();
    }

    private void addIndexDialog(Meta m) {
        LinearLayout form = column();
        Spinner kind = spinner(form, new String[]{"INDEX", "UNIQUE", "PRIMARY KEY"});
        List<CheckBox> boxes = new ArrayList<>();
        for (TableSql.Column c : m.columns) boxes.add(check(form, c.name, false));
        dialog(L.t("+ ইনডেক্স যোগ"), form, L.t("তৈরি করুন"), () -> {
            List<String> names = new ArrayList<>();
            for (int i = 0; i < boxes.size(); i++)
                if (boxes.get(i).isChecked()) names.add(Sql.id(m.columns.get(i).name));
            if (names.isEmpty()) { toast(L.t("খালি রাখা যাবে না")); return; }
            change("ALTER TABLE " + full() + " ADD " + kind.getSelectedItem() + " (" + String.join(",", names) + ")");
        });
    }

    // ---------- টেবিলের কাজ ----------
    private void tableMenu() {
        String[] items = {L.t("CSV এক্সপোর্ট"), L.t("CSV ইম্পোর্ট"), L.t("SQL এক্সপোর্ট"), L.t("তৈরির SQL দেখুন"),
                L.t("নাম বদলান"), L.t("সব সারি মুছুন"), L.t("টেবিল ডিলিট")};
        new AlertDialog.Builder(this).setTitle(table).setItems(items, (d, which) -> {
            if (view && which != 0 && which != 3) { toast(L.t("ভিউতে এই কাজ করা যায় না")); return; }
            if (which == 0) pick(Intent.ACTION_CREATE_DOCUMENT, "text/csv", table + ".csv", CSV_OUT);
            if (which == 1) pick(Intent.ACTION_OPEN_DOCUMENT, "*/*", null, CSV_IN);
            if (which == 2) pick(Intent.ACTION_CREATE_DOCUMENT, "application/sql", table + ".sql", SQL_OUT);
            if (which == 3) run(() -> view ? rows("SHOW CREATE VIEW " + full()).get(0)[1] : createStatement(),
                    sql -> show("SQL", sql));
            if (which == 4) prompt(L.t("নতুন নাম"), table, v -> run(() -> {
                server.query("RENAME TABLE " + full() + " TO " + Sql.id(db) + "." + Sql.id(v));
                return v;
            }, renamed -> { table = renamed; refresh(); }));
            if (which == 5) confirm(L.t("সব সারি স্থায়ীভাবে মুছে যাবে। চালিয়ে যাবেন?"),
                    () -> change("TRUNCATE TABLE " + full()));
            if (which == 6) confirm("'" + table + L.t("' স্থায়ীভাবে ডিলিট করবেন?"), () -> run(() -> {
                server.query("DROP TABLE " + full());
                return true;
            }, ok -> { table = null; refresh(); }));
        }).show();
    }

    private void pick(String action, String type, String name, int code) {
        Intent i = new Intent(action).addCategory(Intent.CATEGORY_OPENABLE).setType(type);
        if (name != null) i.putExtra(Intent.EXTRA_TITLE, name);
        startActivityForResult(i, code);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK || data == null || data.getData() == null || table == null) return;
        Uri uri = data.getData();
        run(() -> {
            if (request == CSV_IN) {
                try (InputStream in = getContentResolver().openInputStream(uri)) { return importCsv(in); }
            }
            try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                if (request == CSV_OUT) exportCsv(out);
                else server.exportTable(db, table, out);
            }
            return L.t("এক্সপোর্ট সম্পন্ন");
        }, message -> { toast(message); refresh(); });
    }

    private void exportCsv(OutputStream target) throws Exception {
        Meta m = meta();
        List<String> select = new ArrayList<>(), header = new ArrayList<>();
        for (TableSql.Column c : m.columns) {
            select.add(TableSql.select(c, 0));
            header.add(c.name);
        }
        File file = File.createTempFile("csv", null, server.tmpDir());
        try {
            server.queryToFile("SELECT " + String.join(",", select) + " FROM " + full(), file);
            try (BufferedReader in = new BufferedReader(new InputStreamReader(
                    new FileInputStream(file), StandardCharsets.UTF_8));
                 Writer out = new BufferedWriter(new OutputStreamWriter(target, StandardCharsets.UTF_8))) {
                out.write('﻿'); // Excel-এ বাংলা ঠিক দেখানোর জন্য
                TableSql.writeCsv(out, header);
                in.readLine(); // কলামের শিরোনাম
                for (String line; (line = in.readLine()) != null; ) {
                    String[] cells = line.split("\t", -1);
                    List<String> row = new ArrayList<>();
                    for (int i = 0; i < cells.length; i++) row.add(TableSql.decode(m.columns.get(i), cells[i]));
                    TableSql.writeCsv(out, row);
                }
            }
        } finally {
            file.delete();
        }
    }

    /** প্রথম সারিতে কলামের নাম থাকতে হবে। পুরোটা এক ট্রানজ্যাকশনে যায়। */
    private String importCsv(InputStream source) throws Exception {
        Meta m = meta();
        File file = File.createTempFile("csv", ".sql", server.tmpDir());
        try {
            int count = 0;
            try (BufferedReader in = new BufferedReader(new InputStreamReader(source, StandardCharsets.UTF_8));
                 Writer out = new BufferedWriter(new OutputStreamWriter(
                         new FileOutputStream(file), StandardCharsets.UTF_8))) {
                List<String> header = TableSql.readCsv(in);
                if (header == null) throw new IOException(L.t("ফাইলটি খালি"));
                List<TableSql.Column> used = new ArrayList<>();
                List<String> names = new ArrayList<>();
                for (String h : header) {
                    String wanted = h == null ? "" : h.replace("﻿", "").trim();
                    TableSql.Column found = null;
                    for (TableSql.Column c : m.columns) if (c.name.equalsIgnoreCase(wanted)) found = c;
                    if (found == null) throw new IOException(L.t("টেবিলে এই কলাম নেই: ") + wanted);
                    used.add(found);
                    if (!found.generated) names.add(Sql.id(found.name));
                }
                out.write("START TRANSACTION;\n");
                for (List<String> row; (row = TableSql.readCsv(in)) != null; ) {
                    if (row.size() == 1 && "".equals(row.get(0)) && used.size() > 1) continue;
                    if (row.size() != used.size())
                        throw new IOException(L.t("কলামের সংখ্যা মেলেনি, সারি: ") + (count + 2));
                    List<String> values = new ArrayList<>();
                    for (int i = 0; i < row.size(); i++)
                        if (!used.get(i).generated) values.add(TableSql.literal(used.get(i), row.get(i)));
                    out.write("INSERT INTO " + full() + " (" + String.join(",", names) + ") VALUES ("
                            + String.join(",", values) + ");\n");
                    count++;
                }
                out.write("COMMIT;\n");
            }
            try (InputStream in = new FileInputStream(file)) { server.importSql(in, ""); }
            return L.t("ইম্পোর্ট হওয়া সারি: ") + count;
        } finally {
            file.delete();
        }
    }

    // ---------- সহায়ক ----------
    private Meta meta() throws Exception {
        String where = " WHERE TABLE_SCHEMA=" + TableSql.text(db) + " AND TABLE_NAME=" + TableSql.text(table);
        Meta m = new Meta();
        for (String[] r : rows("SELECT HEX(COLUMN_NAME), DATA_TYPE, HEX(COLUMN_TYPE), IS_NULLABLE, "
                + "IF(COLUMN_DEFAULT IS NULL,0,1), EXTRA, IS_GENERATED FROM information_schema.COLUMNS"
                + where + " ORDER BY ORDINAL_POSITION")) {
            m.columns.add(new TableSql.Column(unhexText(r[0]), r[1], unhexText(r[2]), r[3].equals("YES"),
                    r[4].equals("1"), r[5].contains("auto_increment"), r[6].equals("ALWAYS")));
        }
        // প্রাইমারি কী, না থাকলে NULL-বিহীন প্রথম ইউনিক ইনডেক্স
        Map<String, List<String>> unique = new LinkedHashMap<>();
        Set<String> nullable = new HashSet<>();
        for (String[] r : rows("SELECT HEX(INDEX_NAME), HEX(COLUMN_NAME), NULLABLE FROM information_schema.STATISTICS"
                + where + " AND NON_UNIQUE=0 ORDER BY INDEX_NAME<>'PRIMARY', INDEX_NAME, SEQ_IN_INDEX")) {
            String index = unhexText(r[0]);
            unique.computeIfAbsent(index, k -> new ArrayList<>()).add(unhexText(r[1]));
            if (r.length > 2 && r[2].equals("YES")) nullable.add(index);
        }
        for (Map.Entry<String, List<String>> e : unique.entrySet()) {
            if (nullable.contains(e.getKey())) continue;
            m.key.addAll(e.getValue());
            break;
        }
        return m;
    }

    private List<String[]> rows(String sql) throws Exception {
        List<String[]> list = new ArrayList<>();
        for (String line : server.column(sql)) list.add(line.split("\t", -1));
        return list;
    }

    private static String unhexText(String h) { return new String(TableSql.unhex(h), StandardCharsets.UTF_8); }

    /** ডাটা বদলানোর কাজ; শেষে পাতা নতুন করে আঁকা হয়। */
    private void change(String sql) {
        run(() -> Long.parseLong(rows(sql + ";\nSELECT ROW_COUNT()").get(0)[0]), count -> {
            toast(L.t("সম্পন্ন। প্রভাবিত সারি: ") + Math.max(0, count));
            refresh();
        });
    }

    private <T> void run(Job<T> job, Done<T> done) {
        WORKER.execute(() -> {
            try {
                T result = job.run();
                handler.post(() -> { if (!isFinishing() && !isDestroyed()) done.accept(result); });
            } catch (Exception e) {
                handler.post(() -> { if (!isFinishing() && !isDestroyed()) error(e.getMessage()); });
            }
        });
    }

    private void error(String message) { show(L.t("ত্রুটি"), String.valueOf(message)); }

    private void show(String heading, String body) {
        TextView t = new TextView(this);
        t.setText(body);
        t.setTextIsSelectable(true);
        t.setTextDirection(View.TEXT_DIRECTION_LTR);
        t.setPadding(dp(16), dp(8), dp(16), dp(8));
        ScrollView s = new ScrollView(this);
        s.addView(t);
        new AlertDialog.Builder(this).setTitle(heading).setView(s).setPositiveButton(L.t("ঠিক আছে"), null).show();
    }

    private void dialog(String heading, View form, String ok, Runnable action) {
        ScrollView s = new ScrollView(this);
        s.addView(form);
        new AlertDialog.Builder(this).setTitle(heading).setView(s)
                .setPositiveButton(ok, (d, w) -> action.run())
                .setNegativeButton(L.t("বাতিল"), null).show();
    }

    private void confirm(String message, Runnable yes) {
        new AlertDialog.Builder(this).setMessage(message)
                .setPositiveButton(L.t("হ্যাঁ"), (d, w) -> yes.run())
                .setNegativeButton(L.t("না"), null).show();
    }

    private void prompt(String heading, String initial, Done<String> done) {
        EditText input = new EditText(this);
        input.setText(initial);
        new AlertDialog.Builder(this).setTitle(heading).setView(input)
                .setPositiveButton(L.t("ঠিক আছে"), (d, w) -> {
                    String v = value(input);
                    if (v.isEmpty()) toast(L.t("খালি রাখা যাবে না"));
                    else done.accept(v);
                })
                .setNegativeButton(L.t("বাতিল"), null).show();
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView text(ViewGroup parent, String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setPadding(0, dp(6), 0, dp(6));
        parent.addView(t);
        return t;
    }

    private TextView cell(TableRow row, String s) {
        TextView t = text(row, s, 14);
        t.setPadding(dp(8), dp(10), dp(8), dp(10));
        t.setSingleLine(true);
        return t;
    }

    private void button(ViewGroup parent, String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(v -> action.run());
        parent.addView(b);
    }

    private EditText field(ViewGroup parent, String label, String initial) {
        text(parent, label, 13);
        EditText e = new EditText(this);
        e.setText(initial);
        parent.addView(e);
        return e;
    }

    private CheckBox check(ViewGroup parent, String label, boolean on) {
        CheckBox c = new CheckBox(this);
        c.setText(label);
        c.setChecked(on);
        parent.addView(c);
        return c;
    }

    private Spinner spinner(ViewGroup parent, String[] items) {
        Spinner s = new Spinner(this);
        s.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, items));
        parent.addView(s);
        return s;
    }

    private static String value(EditText e) { return e.getText().toString().trim(); }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
