package com.mariadroid.server;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.*;

import java.io.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int EXPORT = 1, IMPORT = 2;
    private static final String DEVELOPER = "Abdullah Al Mamun", EMAIL = "mamun995599@gmail.com";
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static volatile String taskMessage = "";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Server server;
    private LinearLayout content;
    private TextView statusView, messageView;
    private LinearLayout progressPanel;
    private TextView progressTitle, progressOverall, progressCurrent, progressSpeed;
    private ProgressBar overallBar, currentBar;
    private boolean wasInstalling, onServerPage;
    private List<String> pendingExport = new ArrayList<>();
    private String pendingImportDb = "";

    private interface Job { String run() throws Exception; }
    private interface Text { void accept(String value) throws Exception; }

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            boolean running = server.isRunning();
            statusView.setText((running ? L.t("● চালু আছে") : L.t("○ বন্ধ আছে"))
                    + (ServerService.busy ? L.t("  (কাজ চলছে…)") : ""));
            statusView.setTextColor(running ? 0xFF2E7D32 : 0xFFC62828);
            String s = ServerService.status, t = taskMessage;
            messageView.setText(t.isEmpty() ? s : s.isEmpty() ? t : s + "\n" + t);
            updateProgress();
            handler.postDelayed(this, 500);
        }
    };

    static Context localized(Context base) {
        L.lang = base.getSharedPreferences("server", Context.MODE_PRIVATE).getString("lang", "bn");
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(new Locale(L.lang)); // আরবীতে লেআউট ডান থেকে বামে হয়
        return base.createConfigurationContext(config);
    }

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(localized(base));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        server = Server.get(this);
        if (state != null) {
            pendingImportDb = state.getString("importDb", "");
            ArrayList<String> dbs = state.getStringArrayList("exportDbs");
            if (dbs != null) pendingExport = dbs;
        }

        LinearLayout root = column();
        root.setPadding(dp(12), dp(8), dp(12), dp(8));
        statusView = text(root, "", 20);
        messageView = text(root, "", 13);
        messageView.setTextIsSelectable(true);
        messageView.setMaxLines(6);

        buildProgressPanel(root);

        LinearLayout tabs = new LinearLayout(this);
        String[] names = {L.t("সার্ভার"), L.t("ডাটাবেস"), L.t("ইউজার"), "SQL", L.t("লগ"), L.t("সেটিংস"), L.t("পরিচিতি")};
        Runnable[] pages = {this::serverPage, this::databasePage, this::userPage,
                this::sqlPage, this::logPage, this::settingsPage, this::aboutPage};
        button(tabs, "🌐", this::chooseLanguage);
        for (int i = 0; i < names.length; i++) {
            final Runnable page = pages[i];
            button(tabs, names[i], () -> {
                onServerPage = false;
                page.run();
            });
        }
        HorizontalScrollView bar = new HorizontalScrollView(this);
        bar.addView(tabs);
        root.addView(bar);

        content = column();
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        serverPage();

        if (state == null && server.installed() && server.prefs.getBoolean("autostart", false) && !server.isRunning())
            ServerService.send(this, ServerService.START);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("importDb", pendingImportDb);
        out.putStringArrayList("exportDbs", new ArrayList<>(pendingExport));
    }

    @Override protected void onResume() { super.onResume(); handler.post(refresh); }
    @Override protected void onPause() { super.onPause(); handler.removeCallbacks(refresh); }

    // ---------- পেজ ----------
    private void serverPage() {
        content.removeAllViews();
        onServerPage = true;
        button(content, L.t("▶ চালু করুন"), () -> {
            if (!server.installed()) toast(L.t("আগে সার্ভার ডাউনলোড করুন"));
            else ServerService.send(this, ServerService.START);
        });
        button(content, L.t("■ বন্ধ করুন"), () -> ServerService.send(this, ServerService.STOP));
        button(content, L.t("⟳ রিস্টার্ট"), () -> {
            if (server.installed()) ServerService.send(this, ServerService.RESTART);
        });

        String v = server.installedVersion();
        text(content, L.t("ইনস্টল করা সংস্করণ: ") + (v.isEmpty() ? L.t("নেই") : "MariaDB " + v), 16);
        button(content, server.installed() ? L.t("আপডেট / পুনরায় ইনস্টল") : L.t("⬇ সার্ভার ডাউনলোড করুন"),
                () -> confirm(L.t("ইন্টারনেট থেকে MariaDB ডাউনলোড হবে (অনেক MB)। আপডেটের আগে ব্যাকআপ নিন।"), () -> {
                    if (server.isRunning()) { toast(L.t("আগে সার্ভার বন্ধ করুন")); return; }
                    if (InstallProgress.CURRENT.active) return;
                    taskMessage = "";
                    InstallProgress.CURRENT.start();
                    wasInstalling = true;
                    ServerService.send(this, ServerService.INSTALL);
                    updateProgress();
                }));
        button(content, L.t("নতুন সংস্করণ আছে কিনা দেখুন"), () -> task(() -> {
            String latest = server.latestVersion();
            return latest.equals(server.installedVersion()) ? L.t("সর্বশেষ সংস্করণই আছে: ") + latest
                    : L.t("নতুন সংস্করণ পাওয়া যাচ্ছে: ") + latest;
        }, null));
        button(content, L.t("সার্ভার মুছুন (ডাটা থাকবে)"), () -> confirm(L.t("সার্ভার ফাইল মুছে ফেলবেন?"),
                () -> task(() -> { server.uninstall(); return L.t("মুছে ফেলা হয়েছে"); }, r -> serverPage())));

        String info = L.t("হোস্ট: 127.0.0.1\nপোর্ট: ") + server.port() + L.t("\nইউজার: root\n")
                + (server.prefs.getBoolean("lan", false)
                ? L.t("LAN ঠিকানা: ") + Server.lanAddresses() + L.t("\n(অন্য ডিভাইস থেকে ঢুকতে '%' হোস্টের ইউজার বানান)")
                : L.t("শুধু এই ফোন থেকে সংযোগ হবে"));
        text(content, info, 15).setTextIsSelectable(true);
        button(content, L.t("root পাসওয়ার্ড দেখুন"), () -> show(L.t("root পাসওয়ার্ড"), server.password()));

        text(content, L.t("রক্ষণাবেক্ষণ"), 18);
        maintenance(L.t("টেবিল পরীক্ষা (check)"), "check");
        maintenance(L.t("টেবিল মেরামত (repair)"), "auto-repair");
        maintenance(L.t("অপ্টিমাইজ"), "optimize");
        maintenance(L.t("আপডেটের পর ডাটা আপগ্রেড"), "upgrade");
        sqlButton(L.t("চলমান সংযোগ"), "SHOW FULL PROCESSLIST");
        sqlButton(L.t("সার্ভার স্ট্যাটাস"), "SHOW GLOBAL STATUS WHERE Variable_name IN "
                + "('Uptime','Threads_connected','Questions','Slow_queries','Bytes_received','Bytes_sent')");
    }

    private void buildProgressPanel(LinearLayout root) {
        progressPanel = column();
        progressTitle = text(progressPanel, "", 15);
        overallBar = bar(progressPanel);
        progressOverall = text(progressPanel, "", 13);
        currentBar = bar(progressPanel);
        progressCurrent = text(progressPanel, "", 13);
        progressSpeed = text(progressPanel, "", 13);
        button(progressPanel, L.t("✖ ডাউনলোড বাতিল করুন"), () -> InstallProgress.CURRENT.cancelled = true);
        progressPanel.setVisibility(View.GONE);
        root.addView(progressPanel);
    }

    private ProgressBar bar(ViewGroup parent) {
        ProgressBar b = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        b.setMax(100);
        parent.addView(b, new LinearLayout.LayoutParams(-1, dp(14)));
        return b;
    }

    private void updateProgress() {
        InstallProgress p = InstallProgress.CURRENT;
        if (p.active) {
            wasInstalling = true;
            progressPanel.setVisibility(View.VISIBLE);
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            boolean preparing = p.total == 0;
            progressTitle.setText(preparing ? L.t("প্যাকেজ তালিকা আনা হচ্ছে…")
                    : (p.installing ? L.t("ইনস্টল হচ্ছে: ") : L.t("ডাউনলোড হচ্ছে: ")) + p.name
                    + "  (" + p.index + "/" + p.count + ")");
            overallBar.setIndeterminate(preparing);
            overallBar.setProgress(p.percent());
            progressOverall.setText(preparing ? "" : L.t("মোট: ") + p.percent() + "%  —  "
                    + InstallProgress.size(p.finished + p.current) + " / " + InstallProgress.size(p.total));
            currentBar.setIndeterminate(preparing || p.installing);
            currentBar.setProgress(p.currentPercent());
            progressCurrent.setText(preparing ? "" : L.t("এই প্যাকেজ: ") + p.currentPercent() + "%  —  "
                    + InstallProgress.size(p.current) + " / " + InstallProgress.size(p.currentSize));
            long left = p.remainingSeconds();
            progressSpeed.setText(p.installing || left < 0 ? ""
                    : L.t("গতি: ") + InstallProgress.size(p.speed) + "/s\n" + L.t("আনুমানিক বাকি সময়: ")
                    + InstallProgress.time(left));
        } else if (wasInstalling) {
            wasInstalling = false;
            progressPanel.setVisibility(View.GONE);
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            show(L.t("সার্ভার ডাউনলোড"), p.error.isEmpty() ? L.t("ইনস্টল সম্পন্ন") : p.error);
            if (onServerPage) serverPage();
        }
    }

    private void chooseLanguage() {
        String[] codes = {"bn", "en", "ar"};
        new AlertDialog.Builder(this).setTitle(L.t("ভাষা"))
                .setItems(new String[]{"বাংলা", "English", "العربية"}, (d, i) -> {
                    server.prefs.edit().putString("lang", codes[i]).apply();
                    L.lang = codes[i];
                    taskMessage = "";
                    ServerService.status = "";
                    recreate();
                }).show();
    }

    private void aboutPage() {
        content.removeAllViews();
        String version = "";
        try { version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (PackageManager.NameNotFoundException ignored) { }
        text(content, "MariaDroid " + version, 24);
        text(content, L.t("অ্যান্ড্রয়েডে MySQL-সামঞ্জস্যপূর্ণ MariaDB সার্ভার"), 15);
        text(content, L.t("ডেভেলপার"), 18);
        text(content, DEVELOPER + "\n" + EMAIL + "\nDhaka, Bangladesh", 16).setTextIsSelectable(true);
        button(content, L.t("✉ ইমেইল পাঠান"), () -> {
            try {
                startActivity(new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + EMAIL))
                        .putExtra(Intent.EXTRA_SUBJECT, "MariaDroid"));
            } catch (ActivityNotFoundException e) {
                toast(L.t("ইমেইল অ্যাপ পাওয়া যায়নি"));
            }
        });
        button(content, L.t("ইমেইল কপি করুন"), () -> {
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("email", EMAIL));
            toast(L.t("কপি হয়েছে"));
        });
        text(content, L.t("ব্যবহৃত সফটওয়্যার"), 18);
        text(content, "MariaDB Server (GPL-2.0)\nTermux packages\nXZ for Java", 14);
    }

    private static void leftToRight(View view) {
        view.setTextDirection(View.TEXT_DIRECTION_LTR);
        view.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
    }

    private void maintenance(String label, String action) {
        button(content, label, () -> task(() -> server.maintenance(action), r -> show(label, r)));
    }

    private void sqlButton(String label, String sql) {
        button(content, label, () -> task(() -> server.query(sql), r -> show(label, r)));
    }

    private void databasePage() {
        content.removeAllViews();
        button(content, L.t("+ নতুন ডাটাবেস"), () -> prompt(L.t("ডাটাবেসের নাম"), "", name -> task(() -> {
            server.query("CREATE DATABASE " + Sql.id(name));
            return L.t("তৈরি হয়েছে: ") + name;
        }, r -> databasePage())));
        button(content, L.t("⬆ ইম্পোর্ট (.sql / .sql.gz)"), () -> prompt(
                L.t("কোন ডাটাবেসে? (ফাইলেই ডাটাবেসের নাম থাকলে খালি রাখুন)"), "", name -> pickImport(name), true));
        button(content, L.t("⬇ সব ডাটাবেস এক্সপোর্ট"), () -> task(() -> join(server.databases()),
                r -> pickExport(split(r), "all-databases.sql")));
        button(content, L.t("এখনই ব্যাকআপ নিন"), () -> task(() -> L.t("ব্যাকআপ: ") + server.backupNow(), null));
        button(content, L.t("ব্যাকআপ থেকে রিস্টোর"), this::restoreDialog);
        LinearLayout list = column();
        content.addView(list);
        if (!server.isRunning()) {
            text(list, L.t("ডাটাবেস দেখতে সার্ভার চালু করুন"), 15);
            return;
        }
        task(() -> join(server.databases()), r -> {
            for (String db : split(r)) button(list, "🗄 " + db, () -> databaseMenu(db));
        });
    }

    private void databaseMenu(String db) {
        String[] items = {L.t("টেবিল ম্যানেজার"), L.t("এক্সপোর্ট"), L.t("ইম্পোর্ট"), L.t("ডিলিট")};
        new AlertDialog.Builder(this).setTitle(db).setItems(items, (d, which) -> {
            if (which == 0) startActivity(new Intent(this, TableActivity.class).putExtra("db", db));
            if (which == 1) pickExport(Collections.singletonList(db), db + ".sql");
            if (which == 2) pickImport(db);
            if (which == 3) confirm("'" + db + L.t("' স্থায়ীভাবে ডিলিট করবেন?"), () -> task(() -> {
                server.query("DROP DATABASE " + Sql.id(db));
                return L.t("ডিলিট হয়েছে");
            }, r -> databasePage()));
        }).show();
    }

    private void restoreDialog() {
        File[] files = server.backupDir().listFiles((d, n) -> n.endsWith(".sql.gz"));
        if (files == null || files.length == 0) { toast(L.t("কোনো ব্যাকআপ নেই")); return; }
        Arrays.sort(files, Collections.reverseOrder());
        String[] names = new String[files.length];
        for (int i = 0; i < files.length; i++) names[i] = files[i].getName();
        new AlertDialog.Builder(this).setTitle(L.t("ব্যাকআপ বেছে নিন")).setItems(names,
                (d, which) -> confirm(L.t("বর্তমান টেবিলের উপর লেখা হবে। রিস্টোর করবেন?"), () -> task(() -> {
                    try (InputStream in = new FileInputStream(files[which])) { server.importSql(in, ""); }
                    return L.t("রিস্টোর সম্পন্ন");
                }, null))).show();
    }

    private void userPage() {
        content.removeAllViews();
        button(content, L.t("+ নতুন ইউজার"), this::newUserDialog);
        LinearLayout list = column();
        content.addView(list);
        if (!server.isRunning()) {
            text(list, L.t("ইউজার দেখতে সার্ভার চালু করুন"), 15);
            return;
        }
        task(() -> join(server.column("SELECT User, Host FROM mysql.user ORDER BY User")), r -> {
            for (String row : split(r)) {
                String[] p = row.split("\t", -1);
                if (p.length < 2) continue;
                button(list, "👤 " + p[0] + " @ " + p[1], () -> userMenu(p[0], p[1]));
            }
        });
    }

    private void newUserDialog() {
        LinearLayout form = column();
        EditText name = field(form, L.t("ইউজার নাম"), "");
        EditText pass = field(form, L.t("পাসওয়ার্ড"), "");
        EditText host = field(form, L.t("হোস্ট (localhost, 127.0.0.1 অথবা %)"), "%");
        EditText db = field(form, L.t("কোন ডাটাবেসে পূর্ণ অধিকার (খালি = কোনোটি না)"), "");
        new AlertDialog.Builder(this).setTitle(L.t("নতুন ইউজার")).setView(form)
                .setPositiveButton(L.t("তৈরি করুন"), (d, w) -> {
                    String n = value(name), p = value(pass), h = value(host), base = value(db);
                    if (n.isEmpty() || p.isEmpty() || h.isEmpty()) { toast(L.t("নাম, পাসওয়ার্ড ও হোস্ট দিন")); return; }
                    task(() -> {
                        String who = Sql.str(n) + "@" + Sql.str(h);
                        server.query("CREATE USER " + who + " IDENTIFIED BY " + Sql.str(p));
                        if (!base.isEmpty()) server.query("GRANT ALL PRIVILEGES ON " + Sql.id(base) + ".* TO " + who);
                        return L.t("ইউজার তৈরি হয়েছে");
                    }, r -> userPage());
                }).setNegativeButton(L.t("বাতিল"), null).show();
    }

    private void userMenu(String user, String host) {
        String who = Sql.str(user) + "@" + Sql.str(host);
        String[] items = {L.t("অধিকার দেখুন"), L.t("পাসওয়ার্ড বদলান"), L.t("ডাটাবেসে অধিকার দিন"), L.t("ডিলিট")};
        new AlertDialog.Builder(this).setTitle(user + " @ " + host).setItems(items, (d, which) -> {
            if (which == 0) task(() -> server.query("SHOW GRANTS FOR " + who), r -> show(L.t("অধিকার"), r));
            else if (user.equals("root") || user.equals("mariadb.sys"))
                toast(L.t("সিস্টেম ইউজার। root পাসওয়ার্ড সেটিংস থেকে বদলান।"));
            else if (which == 1) prompt(L.t("নতুন পাসওয়ার্ড"), "", p -> task(() -> {
                server.query("ALTER USER " + who + " IDENTIFIED BY " + Sql.str(p));
                return L.t("পাসওয়ার্ড বদলেছে");
            }, null));
            else if (which == 2) prompt(L.t("ডাটাবেসের নাম"), "", db -> task(() -> {
                server.query("GRANT ALL PRIVILEGES ON " + Sql.id(db) + ".* TO " + who);
                return L.t("অধিকার দেওয়া হয়েছে");
            }, null));
            else confirm(user + L.t(" ডিলিট করবেন?"), () -> task(() -> {
                server.query("DROP USER " + who);
                return L.t("ডিলিট হয়েছে");
            }, r -> userPage()));
        }).show();
    }

    private void sqlPage() {
        content.removeAllViews();
        EditText db = field(content, L.t("ডাটাবেস (ঐচ্ছিক)"), "");
        EditText sql = field(content, L.t("SQL লিখুন"), "");
        sql.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        sql.setMinLines(5);
        leftToRight(sql);
        TextView[] out = new TextView[1];
        button(content, L.t("▶ রান করুন"), () -> {
            String q = value(sql), base = value(db);
            if (q.isEmpty()) return;
            out[0].setText(L.t("চলছে…"));
            task(() -> server.query((base.isEmpty() ? "" : "USE " + Sql.id(base) + ";\n") + q), r -> {
                String shown = r.length() > 20000 ? r.substring(0, 20000) + L.t("\n… (বাকি অংশ কাটা হয়েছে)") : r;
                out[0].setText(shown.isEmpty() ? L.t("সম্পন্ন (কোনো ফলাফল নেই)") : shown);
            });
        });
        HorizontalScrollView h = new HorizontalScrollView(this);
        out[0] = new TextView(this);
        out[0].setTypeface(android.graphics.Typeface.MONOSPACE);
        out[0].setTextIsSelectable(true);
        h.addView(out[0]);
        leftToRight(out[0]);
        leftToRight(h);
        content.addView(h);
    }

    private void logPage() {
        content.removeAllViews();
        button(content, L.t("রিফ্রেশ"), this::logPage);
        button(content, L.t("লগ কপি করুন"), () -> {
            getSystemService(ClipboardManager.class).setPrimaryClip(
                    ClipData.newPlainText("log", Server.tail(server.logFile(), 100000)));
            toast(L.t("কপি হয়েছে"));
        });
        button(content, L.t("লগ পরিষ্কার করুন"), () -> { server.logFile().delete(); logPage(); });
        String log = Server.tail(server.logFile(), 30000);
        TextView view = text(content, log.isEmpty() ? L.t("লগ খালি") : log, 12);
        view.setTextIsSelectable(true);
        if (!log.isEmpty()) leftToRight(view);
    }

    private void settingsPage() {
        content.removeAllViews();
        SharedPreferences p = server.prefs;
        button(content, L.t("📝 my.cnf সম্পাদনা (সব অপশন)"), this::configPage);
        EditText port = number(content, L.t("পোর্ট (1024–65535)"), p.getInt("port", 3306));
        EditText maxconn = number(content, L.t("সর্বোচ্চ সংযোগ"), p.getInt("maxconn", 30));
        EditText buffer = number(content, L.t("InnoDB বাফার (MB)"), p.getInt("buffer", 64));
        EditText hours = number(content, L.t("অটো ব্যাকআপ: কত ঘণ্টা পরপর (0 = বন্ধ)"), p.getInt("autoBackupHours", 0));
        EditText keep = number(content, L.t("কয়টি ব্যাকআপ রাখা হবে"), p.getInt("keep", 7));
        EditText backupDir = field(content, L.t("ব্যাকআপ ফোল্ডার"), server.backupDir().getPath());
        EditText extra = field(content, L.t("অতিরিক্ত অপশন (প্রতি লাইনে একটি, যেমন --general-log=1)"),
                p.getString("extra", ""));
        extra.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        EditText mirror = field(content, L.t("ডাউনলোড মিরর"), p.getString("mirror", Server.DEFAULT_MIRROR));
        CheckBox lan = check(L.t("LAN/WiFi থেকে সংযোগ অনুমতি"), p.getBoolean("lan", false));
        CheckBox boot = check(L.t("ফোন চালু হলে সার্ভার চালু"), p.getBoolean("boot", false));
        CheckBox auto = check(L.t("অ্যাপ খুললে সার্ভার চালু"), p.getBoolean("autostart", false));
        CheckBox wake = check(L.t("স্ক্রিন বন্ধেও সচল রাখুন (wake lock)"), p.getBoolean("wakelock", true));

        button(content, L.t("💾 সেটিংস সেভ করুন"), () -> {
            int pt = parse(port, 0);
            if (pt < 1024 || pt > 65535) { toast(L.t("পোর্ট 1024–65535 এর মধ্যে দিন")); return; }
            p.edit().putInt("port", pt)
                    .putInt("maxconn", Math.max(1, parse(maxconn, 30)))
                    .putInt("buffer", Math.max(8, parse(buffer, 64)))
                    .putInt("autoBackupHours", parse(hours, 0))
                    .putInt("keep", Math.max(1, parse(keep, 7)))
                    .putString("backupdir", value(backupDir))
                    .putString("extra", value(extra))
                    .putString("mirror", value(mirror))
                    .putBoolean("lan", lan.isChecked())
                    .putBoolean("boot", boot.isChecked())
                    .putBoolean("autostart", auto.isChecked())
                    .putBoolean("wakelock", wake.isChecked())
                    .apply();
            toast(L.t("সেভ হয়েছে। চালু থাকলে রিস্টার্ট করুন।"));
        });

        button(content, L.t("root পাসওয়ার্ড বদলান"), () -> prompt(L.t("নতুন root পাসওয়ার্ড"), "", pw -> {
            server.resetRootPassword(pw);
            toast(L.t("রিস্টার্ট করলে কার্যকর হবে"));
        }));

        text(content, L.t("ডাটা ফোল্ডার"), 18);
        text(content, server.dataDir().getPath(), 13).setTextIsSelectable(true);
        button(content, L.t("স্টোরেজ পারমিশন দিন"), () -> requestPermissions(new String[]{
                Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE}, 9));
        button(content, L.t("ফোল্ডার ব্রাউজ করুন"), () -> {
            if (!Server.hasStorage(this)) toast(L.t("আগে স্টোরেজ পারমিশন দিন"));
            else browse(Environment.getExternalStorageDirectory());
        });
        button(content, L.t("পাথ লিখে সেট করুন"), () -> prompt(L.t("পূর্ণ পাথ"), server.dataDir().getPath(),
                path -> chooseDataDir(new File(path))));
        button(content, L.t("ডিফল্ট (অ্যাপের ভেতরে) ফোল্ডার"), () -> chooseDataDir(server.defaultDataDir()));
        button(content, L.t("ব্যাটারি অপ্টিমাইজেশন সেটিংস"),
                () -> startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)));
    }

    private void configPage() {
        content.removeAllViews();
        button(content, L.t("← সেটিংসে ফিরুন"), this::settingsPage);
        EditText editor = field(content, "my.cnf", "");
        editor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        editor.setTypeface(android.graphics.Typeface.MONOSPACE);
        editor.setTextSize(13);
        leftToRight(editor);
        try { editor.setText(server.readConfig()); }
        catch (IOException e) { show(L.t("ত্রুটি"), String.valueOf(e.getMessage())); return; }
        // বোতামগুলো লম্বা লেখার উপরে রাখা
        LinearLayout actions = column();
        content.addView(actions, 1);
        button(actions, L.t("💾 যাচাই করে সেভ করুন"), () -> {
            String text = editor.getText().toString();
            task(() -> {
                if (server.installed()) server.checkConfig(text);
                server.saveConfig(text);
                return server.installed() ? L.t("সেভ হয়েছে। রিস্টার্ট করলে কার্যকর হবে।")
                        : L.t("যাচাই ছাড়া সেভ হয়েছে (সার্ভার এখনো ইনস্টল হয়নি)");
            }, r -> show("my.cnf", r));
        });
        button(actions, L.t("ডিফল্ট টেমপ্লেট বসান"),
                () -> confirm(L.t("বর্তমান লেখা বদলে টেমপ্লেট বসবে (সেভ না করা পর্যন্ত কার্যকর নয়)।"),
                        () -> editor.setText(MyCnf.template())));
    }

    private void browse(File dir) {
        List<String> names = new ArrayList<>();
        names.add(L.t("⬆ উপরে যান"));
        File[] children = dir.listFiles(File::isDirectory);
        if (children != null) {
            Arrays.sort(children);
            for (File c : children) names.add(c.getName());
        }
        new AlertDialog.Builder(this).setTitle(dir.getPath())
                .setItems(names.toArray(new String[0]), (d, i) -> {
                    if (i > 0) browse(new File(dir, names.get(i)));
                    else browse(dir.getParentFile() == null ? dir : dir.getParentFile());
                })
                .setPositiveButton(L.t("এটি নিন"), (d, w) -> chooseDataDir(dir))
                .setNeutralButton(L.t("নতুন ফোল্ডার"), (d, w) -> prompt(L.t("ফোল্ডারের নাম"), "MariaDB", n -> {
                    File f = new File(dir, n);
                    if (!f.isDirectory() && !f.mkdirs()) toast(L.t("তৈরি করা যায়নি"));
                    else browse(f);
                }))
                .show();
    }

    private void chooseDataDir(File dir) {
        new AlertDialog.Builder(this).setTitle(L.t("ডাটা ফোল্ডার"))
                .setMessage(dir.getPath() + L.t("\n\nবাইরের স্টোরেজে ডাটা রাখলে ধীর হতে পারে এবং অন্য অ্যাপ ফাইল দেখতে পারবে।"))
                .setPositiveButton(L.t("ডাটা কপি করে"), (d, w) -> moveData(dir, true))
                .setNeutralButton(L.t("শুধু সেট করুন"), (d, w) -> moveData(dir, false))
                .setNegativeButton(L.t("বাতিল"), null).show();
    }

    private void moveData(File dir, boolean copy) {
        task(() -> { server.changeDataDir(dir, copy); return L.t("ডাটা ফোল্ডার: ") + dir; }, r -> settingsPage());
    }

    // ---------- ফাইল পিকার ----------
    private void pickExport(List<String> dbs, String name) {
        if (dbs.isEmpty()) { toast(L.t("কোনো ডাটাবেস নেই")); return; }
        pendingExport = new ArrayList<>(dbs);
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/sql").putExtra(Intent.EXTRA_TITLE, name);
        startActivityForResult(i, EXPORT);
    }

    private void pickImport(String database) {
        pendingImportDb = database;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        startActivityForResult(i, IMPORT);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (request == EXPORT) {
            List<String> dbs = new ArrayList<>(pendingExport);
            task(() -> {
                try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                    server.export(dbs, out, false);
                }
                return L.t("এক্সপোর্ট সম্পন্ন");
            }, null);
        } else if (request == IMPORT) {
            String db = pendingImportDb;
            task(() -> {
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    server.importSql(in, db);
                }
                return L.t("ইম্পোর্ট সম্পন্ন");
            }, r -> databasePage());
        }
    }

    // ---------- সহায়ক ----------
    private void task(Job job, Text done) {
        taskMessage = L.t("কাজ চলছে…");
        WORKER.execute(() -> {
            try {
                String result = job.run();
                taskMessage = result.length() < 200 && done == null ? result : "";
                handler.post(() -> {
                    if (isFinishing() || isDestroyed() || done == null) return;
                    try { done.accept(result); } catch (Exception e) { show(L.t("ত্রুটি"), String.valueOf(e.getMessage())); }
                });
            } catch (Exception e) {
                taskMessage = "";
                handler.post(() -> {
                    if (!isFinishing() && !isDestroyed()) show(L.t("ত্রুটি"), String.valueOf(e.getMessage()));
                });
            }
        });
    }

    private static String join(List<String> list) { return String.join("\n", list); }

    private static List<String> split(String s) {
        return s.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(s.split("\n")));
    }

    private void show(String title, String body) {
        TextView t = new TextView(this);
        t.setText(body.isEmpty() ? L.t("কোনো ফলাফল নেই") : body);
        t.setTextIsSelectable(true);
        t.setPadding(dp(16), dp(8), dp(16), dp(8));
        ScrollView s = new ScrollView(this);
        s.addView(t);
        new AlertDialog.Builder(this).setTitle(title).setView(s).setPositiveButton(L.t("ঠিক আছে"), null).show();
    }

    private void confirm(String message, Runnable yes) {
        new AlertDialog.Builder(this).setMessage(message)
                .setPositiveButton(L.t("হ্যাঁ"), (d, w) -> yes.run())
                .setNegativeButton(L.t("না"), null).show();
    }

    private void prompt(String title, String initial, Text done) { prompt(title, initial, done, false); }

    private void prompt(String title, String initial, Text done, boolean allowEmpty) {
        EditText input = new EditText(this);
        input.setText(initial);
        new AlertDialog.Builder(this).setTitle(title).setView(input)
                .setPositiveButton(L.t("ঠিক আছে"), (d, w) -> {
                    String v = value(input);
                    if (v.isEmpty() && !allowEmpty) { toast(L.t("খালি রাখা যাবে না")); return; }
                    try { done.accept(v); } catch (Exception e) { show(L.t("ত্রুটি"), String.valueOf(e.getMessage())); }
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

    private Button button(ViewGroup parent, String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener((View v) -> action.run());
        parent.addView(b);
        return b;
    }

    private EditText field(ViewGroup parent, String label, String initial) {
        text(parent, label, 13);
        EditText e = new EditText(this);
        e.setText(initial);
        parent.addView(e);
        return e;
    }

    private EditText number(ViewGroup parent, String label, int initial) {
        EditText e = field(parent, label, String.valueOf(initial));
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        return e;
    }

    private CheckBox check(String label, boolean on) {
        CheckBox c = new CheckBox(this);
        c.setText(label);
        c.setChecked(on);
        content.addView(c);
        return c;
    }

    private static String value(EditText e) { return e.getText().toString().trim(); }

    private static int parse(EditText e, int fallback) {
        try { return Integer.parseInt(value(e)); } catch (NumberFormatException x) { return fallback; }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
