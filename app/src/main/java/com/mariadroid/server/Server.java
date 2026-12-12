package com.mariadroid.server;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.Build;
import android.os.Environment;
import android.system.Os;
import android.system.OsConstants;

import org.tukaani.xz.XZInputStream;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** MariaDB ইনস্টল, চালু/বন্ধ, SQL, ব্যাকআপ — সব কাজ এখানে। */
final class Server {
    interface Progress { void update(String message); }

    static final String DEFAULT_MIRROR = "https://packages.termux.dev/apt/termux-main";
    private static Server instance;

    static synchronized Server get(Context c) {
        if (instance == null) instance = new Server(c.getApplicationContext());
        return instance;
    }

    final Context context;
    final SharedPreferences prefs;
    private Process process;

    private Server(Context context) {
        this.context = context;
        prefs = context.getSharedPreferences("server", Context.MODE_PRIVATE);
        L.lang = prefs.getString("lang", "bn");
        if (!prefs.contains("password")) {
            String chars = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKMNPQRSTUVWXYZ23456789";
            SecureRandom r = new SecureRandom();
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 12; i++) b.append(chars.charAt(r.nextInt(chars.length())));
            prefs.edit().putString("password", b.toString()).apply();
        }
    }

    // ---------- পাথ ----------
    File usr() { return new File(context.getFilesDir(), "usr"); }
    File bin(String name) { return new File(usr(), "bin/" + name); }
    File runDir() { return mkdirs(new File(context.getFilesDir(), "run")); }
    File socket() { return new File(runDir(), "db.sock"); }
    File pidFile() { return new File(runDir(), "db.pid"); }
    File logFile() { return new File(runDir(), "error.log"); }
    File tmpDir() { return mkdirs(new File(context.getCacheDir(), "tmp")); }
    File defaultDataDir() { return new File(context.getFilesDir(), "data"); }
    File dataDir() { return new File(prefs.getString("datadir", defaultDataDir().getPath())); }

    File backupDir() {
        File f = new File(prefs.getString("backupdir",
                new File(context.getExternalFilesDir(null), "backups").getPath()));
        return mkdirs(f);
    }

    private static File mkdirs(File f) { f.mkdirs(); return f; }

    int port() {
        int fallback = prefs.getInt("port", 3306);
        try {
            String v = MyCnf.serverOptions(readConfig()).get("port");
            return v == null ? fallback : Integer.parseInt(v);
        } catch (IOException | NumberFormatException e) {
            return fallback;
        }
    }

    // ---------- my.cnf ----------
    File configFile() { return new File(context.getFilesDir(), "my.cnf"); }

    String readConfig() throws IOException {
        if (!configFile().exists()) return MyCnf.template();
        try (InputStream in = new FileInputStream(configFile())) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            copy(in, out);
            return out.toString("UTF-8");
        }
    }

    private static void write(File f, String text) throws IOException {
        try (OutputStream out = new FileOutputStream(f)) {
            out.write((text + "\n").getBytes(StandardCharsets.UTF_8));
        }
    }

    void saveConfig(String text) throws IOException { write(configFile(), text); }

    /** সেভ না করেই লেখাটি সার্ভার দিয়ে যাচাই করা (ভুল অপশন ধরা পড়ে)। */
    String checkConfig(String text) throws Exception {
        if (!installed()) throw new IOException(L.t("যাচাই করতে আগে সার্ভার ডাউনলোড করুন"));
        File candidate = new File(tmpDir(), "check.cnf");
        File log = new File(tmpDir(), "check.log");
        write(candidate, text);
        try {
            List<String> cmd = serverCommand(candidate);
            cmd.add("--help");
            cmd.add("--verbose");
            Process p = builder(cmd).redirectErrorStream(true).redirectOutput(log).start();
            if (p.waitFor() == 0) return L.t("my.cnf-এ কোনো ত্রুটি পাওয়া যায়নি");
            StringBuilder errors = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(
                    new FileInputStream(log), StandardCharsets.UTF_8))) {
                for (String line; (line = r.readLine()) != null; )
                    if (line.contains("[ERROR]")) errors.append(line).append('\n');
            }
            throw new IOException(L.t("my.cnf-এ ভুল আছে:\n") + (errors.length() > 0 ? errors : tail(log, 2000)));
        } finally {
            candidate.delete();
            log.delete();
        }
    }
    String password() { return prefs.getString("password", ""); }
    boolean installed() { return bin("mariadbd").exists(); }
    String installedVersion() { return prefs.getString("version", ""); }

    // ---------- ডাউনলোড / আপডেট ----------
    private static String arch() throws IOException {
        for (String abi : Build.SUPPORTED_ABIS) {
            if (abi.equals("arm64-v8a")) return "aarch64";
            if (abi.equals("armeabi-v7a")) return "arm";
            if (abi.equals("x86_64")) return "x86_64";
            if (abi.equals("x86")) return "i686";
        }
        throw new IOException(L.t("এই ডিভাইসের CPU সাপোর্টেড নয়"));
    }

    private String mirror() { return prefs.getString("mirror", DEFAULT_MIRROR).replaceAll("/+$", ""); }

    private PackageIndex fetchIndex() throws IOException {
        String url = mirror() + "/dists/stable/main/binary-" + arch() + "/Packages";
        try (InputStream in = open(url)) {
            return PackageIndex.parse(in);
        }
    }

    private static InputStream open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(30000);
        c.setReadTimeout(60000);
        if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode() + " : " + url);
        return c.getInputStream();
    }

    String latestVersion() throws IOException {
        PackageIndex.Pkg p = fetchIndex().packages.get("mariadb");
        if (p == null) throw new IOException(L.t("রিপোজিটরিতে mariadb নেই"));
        return p.version;
    }

    /** নতুন কপি আলাদা ফোল্ডারে বানিয়ে, সফল হলে তবেই পুরোনোটা বদলানো হয়। */
    synchronized void install(Progress progress) throws Exception {
        InstallProgress state = InstallProgress.CURRENT;
        File staging = new File(context.getFilesDir(), "usr.new");
        try {
            if (isRunning()) throw new IOException(L.t("আগে সার্ভার বন্ধ করুন"));
            progress.update(L.t("প্যাকেজ তালিকা আনা হচ্ছে…"));
            PackageIndex index = fetchIndex();
            List<PackageIndex.Pkg> list = index.resolve("mariadb");
            long total = 0;
            for (PackageIndex.Pkg p : list) total += p.size;
            state.total = total;
            state.count = list.size();

            File cache = mkdirs(new File(context.getCacheDir(), "debs"));
            delete(staging);
            mkdirs(staging);
            int n = 0;
            for (PackageIndex.Pkg p : list) {
                checkCancelled();
                String label = "(" + (++n) + "/" + list.size() + ") " + p.name;
                state.beginPackage(p.name, n, p.size);
                File deb = new File(cache, p.sha256 + ".deb");
                if (!deb.exists() || !sha256(deb).equals(p.sha256)) {
                    progress.update(L.t("ডাউনলোড ") + label);
                    download(mirror() + "/" + p.filename, deb);
                    if (!sha256(deb).equals(p.sha256)) {
                        deb.delete();
                        throw new IOException(L.t("চেকসাম মেলেনি: ") + p.name);
                    }
                }
                state.installingPackage();
                progress.update(L.t("ইনস্টল ") + label);
                extract(deb, staging);
                state.finishPackage();
            }
            checkCancelled();
            if (!new File(staging, "bin/mariadbd").exists()) throw new IOException(L.t("mariadbd পাওয়া যায়নি"));

            File old = new File(context.getFilesDir(), "usr.old");
            delete(old);
            if (usr().exists() && !usr().renameTo(old)) throw new IOException(L.t("পুরোনো সার্ভার সরানো যায়নি"));
            if (!staging.renameTo(usr())) {
                old.renameTo(usr());
                throw new IOException(L.t("নতুন সার্ভার বসানো যায়নি"));
            }
            delete(old);
            delete(cache);
            prefs.edit().putString("version", index.packages.get("mariadb").version).apply();
            progress.update(L.t("সার্ভার ইনস্টল সম্পন্ন"));
        } catch (Exception e) {
            state.error = state.cancelled ? L.t("ডাউনলোড বাতিল হয়েছে") : String.valueOf(e.getMessage());
            throw new IOException(state.error, e);
        } finally {
            delete(staging);
            state.active = false;
        }
    }

    private static void checkCancelled() throws IOException {
        if (InstallProgress.CURRENT.cancelled) throw new IOException(L.t("ডাউনলোড বাতিল হয়েছে"));
    }

    private void download(String url, File file) throws IOException {
        try (InputStream in = open(url); OutputStream out = new FileOutputStream(file)) {
            byte[] buf = new byte[32768];
            for (int n; (n = in.read(buf)) > 0; ) {
                checkCancelled();
                out.write(buf, 0, n);
                InstallProgress.CURRENT.received(n, android.os.SystemClock.elapsedRealtime());
            }
        }
    }

    private void extract(File deb, final File root) throws IOException {
        final String marker = "data/data/com.termux/files/usr/";
        final String base = root.getCanonicalPath() + "/";
        DebArchive.Sink sink = new DebArchive.Sink() {
            private File target(String path) throws IOException {
                String p = path.replaceFirst("^(\\./|/)+", "");
                if (!p.startsWith(marker) || p.length() == marker.length()) return null;
                File f = new File(root, p.substring(marker.length()));
                File parent = mkdirs(f.getParentFile());
                if (!(parent.getCanonicalPath() + "/").startsWith(base))
                    throw new IOException(L.t("অনিরাপদ পাথ: ") + path);
                return f;
            }
            public void directory(String path) throws IOException {
                File f = target(path);
                if (f != null) mkdirs(f);
            }
            public void file(String path, InputStream data, int mode) throws IOException {
                File f = target(path);
                if (f == null) return;
                f.delete();
                try (OutputStream out = new FileOutputStream(f)) { copy(data, out); }
                chmod(f, (mode & 0111) != 0 ? 0700 : 0600);
            }
            public void symlink(String path, String to) throws IOException {
                File f = target(path);
                if (f == null) return;
                // Termux-এর পূর্ণ পাথ আমাদের ফোল্ডারে ঘুরিয়ে দেওয়া
                if (to.startsWith("/" + marker)) to = new File(usr(), to.substring(marker.length() + 1)).getPath();
                f.delete();
                try { Os.symlink(to, f.getPath()); } catch (Exception e) { throw new IOException(e); }
            }
            public void hardlink(String path, String to) throws IOException {
                File f = target(path), source = target(to);
                if (f == null || source == null) return;
                f.delete();
                File finalSource = new File(usr(), source.getPath().substring(root.getPath().length() + 1));
                try { Os.symlink(finalSource.getPath(), f.getPath()); }
                catch (Exception e) { throw new IOException(e); }
            }
        };
        try (InputStream in = new BufferedInputStream(new FileInputStream(deb))) {
            DebArchive.untar(new XZInputStream(DebArchive.dataMember(in)), sink);
        }
    }

    private static void chmod(File f, int mode) throws IOException {
        try { Os.chmod(f.getPath(), mode); } catch (Exception e) { throw new IOException(e); }
    }

    synchronized void uninstall() throws IOException {
        if (isRunning()) throw new IOException(L.t("আগে সার্ভার বন্ধ করুন"));
        delete(usr());
        prefs.edit().remove("version").apply();
    }

    // ---------- প্রসেস ----------
    private ProcessBuilder builder(List<String> command) {
        ProcessBuilder pb = new ProcessBuilder(command);
        Map<String, String> env = pb.environment();
        env.put("LD_LIBRARY_PATH", new File(usr(), "lib") + ":" + new File(usr(), "lib/mariadb"));
        env.put("PATH", new File(usr(), "bin") + ":/system/bin");
        env.put("PREFIX", usr().getPath());
        env.put("TMPDIR", tmpDir().getPath());
        env.put("HOME", context.getFilesDir().getPath());
        env.put("OPENSSL_CONF", "/dev/null");
        pb.directory(context.getFilesDir());
        return pb;
    }

    private List<String> serverCommand(File config) {
        return new ArrayList<>(Arrays.asList(
                // --defaults-file অবশ্যই প্রথম আর্গুমেন্ট হতে হবে
                bin("mariadbd").getPath(), "--defaults-file=" + config,
                "--basedir=" + usr(),
                "--datadir=" + dataDir(),
                "--tmpdir=" + tmpDir(),
                "--plugin-dir=" + new File(usr(), "lib/mariadb/plugin"),
                "--lc-messages-dir=" + new File(usr(), "share/mariadb"),
                "--character-sets-dir=" + new File(usr(), "share/mariadb/charsets"),
                "--innodb-use-native-aio=0"));
    }

    private static void setting(List<String> cmd, Map<String, String> own, String key, String value) {
        // অক্ষরসেট বদলালে ডিফল্ট collation চাপিয়ে দেওয়া হবে না
        if (key.equals("collation-server") && own.containsKey("character-set-server")) return;
        if (!own.containsKey(key)) cmd.add("--" + key + "=" + value);
    }

    boolean dataInitialized() { return new File(dataDir(), "mysql").isDirectory(); }

    private void initializeData(Progress progress) throws Exception {
        File data = dataDir();
        if (!data.isDirectory() && !data.mkdirs()) throw new IOException(L.t("ডাটা ফোল্ডার তৈরি করা যায়নি: ") + data);
        String[] existing = data.list();
        if (existing == null) throw new IOException(L.t("ডাটা ফোল্ডার পড়া যাচ্ছে না (স্টোরেজ পারমিশন দিন): ") + data);
        if (existing.length > 0)
            throw new IOException(L.t("ফোল্ডারটি খালি নয় এবং এতে ডাটাবেসও নেই। খালি ফোল্ডার বেছে নিন: ") + data);
        progress.update(L.t("নতুন ডাটাবেস তৈরি হচ্ছে…"));

        File script = new File(tmpDir(), "bootstrap.sql");
        try (OutputStream out = new FileOutputStream(script)) {
            out.write("CREATE DATABASE IF NOT EXISTS mysql;\nUSE mysql;\nSET @auth_root_socket=NULL;\n"
                    .getBytes(StandardCharsets.UTF_8));
            File share = new File(usr(), "share/mariadb");
            String[] files = {"system_tables", "performance_tables", "system_tables_data"};
            for (String name : files) append(out, share, name, true);
            append(out, share, "fill_help_tables.sql", false);
            append(out, share, "maria_add_gis_sp_bootstrap.sql", false);
            append(out, share, "mariadb_sys_schema.sql", false);
        }
        if (!configFile().exists()) saveConfig(MyCnf.template());
        List<String> cmd = serverCommand(configFile());
        cmd.add("--bootstrap");
        cmd.add("--log-warnings=0");
        cmd.add("--enforce-storage-engine=");
        cmd.add("--net-buffer-length=16K");
        cmd.add("--max-allowed-packet=8M");
        File log = new File(tmpDir(), "bootstrap.log");
        Process p = builder(cmd).redirectInput(script).redirectErrorStream(true).redirectOutput(log).start();
        int code = p.waitFor();
        script.delete();
        if (code != 0) {
            // ফোল্ডারটি আগে খালি ছিল, তাই আধা-তৈরি ফাইলগুলো মুছে ফেলা নিরাপদ
            File[] partial = data.listFiles();
            if (partial != null) for (File f : partial) delete(f);
            throw new IOException(L.t("ডাটাবেস তৈরি ব্যর্থ:\n") + tail(log, 3000));
        }
    }

    private static void append(OutputStream out, File share, String name, boolean required) throws IOException {
        File f = new File(share, name);
        if (required) {
            f = new File(share, "mariadb_" + name + ".sql");
            if (!f.exists()) f = new File(share, "mysql_" + name + ".sql");
            if (!f.exists()) throw new IOException(L.t("ফাইল নেই: ") + name);
        }
        if (!f.exists()) return;
        try (InputStream in = new FileInputStream(f)) { copy(in, out); }
        out.write('\n');
    }

    boolean isRunning() {
        return (process != null && process.isAlive()) || connectable();
    }

    private boolean connectable() {
        try (LocalSocket s = new LocalSocket()) {
            s.connect(new LocalSocketAddress(socket().getPath(), LocalSocketAddress.Namespace.FILESYSTEM));
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    synchronized void start(Progress progress) throws Exception {
        if (!installed()) throw new IOException(L.t("আগে সার্ভার ডাউনলোড করুন"));
        if (isRunning()) return;
        if (!dataInitialized()) {
            initializeData(progress);
            new File(dataDir(), ".root_ready").delete();
        }
        progress.update(L.t("সার্ভার চালু হচ্ছে…"));
        socket().delete();
        if (logFile().length() > 2_000_000) logFile().delete();

        if (!configFile().exists()) saveConfig(MyCnf.template());
        Map<String, String> own = MyCnf.serverOptions(readConfig());
        List<String> cmd = serverCommand(configFile());
        cmd.add("--socket=" + socket());
        cmd.add("--pid-file=" + pidFile());
        cmd.add("--skip-name-resolve");
        // my.cnf-এ থাকলে সেটিই চলবে, না থাকলে সেটিংস পেজের মান
        setting(cmd, own, "port", String.valueOf(port()));
        setting(cmd, own, "bind-address", prefs.getBoolean("lan", false) ? "0.0.0.0" : "127.0.0.1");
        setting(cmd, own, "character-set-server", "utf8mb4");
        setting(cmd, own, "collation-server", "utf8mb4_unicode_ci");
        setting(cmd, own, "max-connections", String.valueOf(prefs.getInt("maxconn", 30)));
        setting(cmd, own, "innodb-buffer-pool-size", prefs.getInt("buffer", 64) + "M");
        for (String line : prefs.getString("extra", "").split("\n"))
            if (line.trim().startsWith("--")) cmd.add(line.trim());

        // প্রথমবার (বা পাসওয়ার্ড বদলালে) root অ্যাকাউন্ট সেট করা
        File marker = new File(dataDir(), ".root_ready");
        File init = new File(runDir(), "init.sql");
        boolean setRoot = !marker.exists();
        if (setRoot) {
            String pw = Sql.str(password());
            String sql = "DELETE FROM mysql.global_priv WHERE User='';\n"
                    + "FLUSH PRIVILEGES;\n"
                    + "CREATE USER IF NOT EXISTS 'root'@'localhost';\n"
                    + "CREATE USER IF NOT EXISTS 'root'@'127.0.0.1';\n"
                    + "ALTER USER 'root'@'localhost' IDENTIFIED BY " + pw + ";\n"
                    + "ALTER USER 'root'@'127.0.0.1' IDENTIFIED BY " + pw + ";\n"
                    + "GRANT ALL PRIVILEGES ON *.* TO 'root'@'localhost' WITH GRANT OPTION;\n"
                    + "GRANT ALL PRIVILEGES ON *.* TO 'root'@'127.0.0.1' WITH GRANT OPTION;\n"
                    + "FLUSH PRIVILEGES;\n";
            try (OutputStream out = new FileOutputStream(init)) {
                out.write(sql.getBytes(StandardCharsets.UTF_8));
            }
            cmd.add("--init-file=" + init);
        }

        process = builder(cmd).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(logFile())).start();
        try {
            for (int i = 0; i < 120; i++) {
                Thread.sleep(500);
                if (!process.isAlive())
                    throw new IOException(L.t("সার্ভার বন্ধ হয়ে গেছে:\n") + tail(logFile(), 3000));
                if (connectable() && (!setRoot || ping())) {
                    if (setRoot) marker.createNewFile();
                    progress.update(L.t("সার্ভার চালু আছে, পোর্ট ") + port());
                    return;
                }
            }
            throw new IOException(L.t("সার্ভার সাড়া দিচ্ছে না। লগ দেখুন।"));
        } finally {
            init.delete();
        }
    }

    private boolean ping() {
        try { query("SELECT 1"); return true; } catch (Exception e) { return false; }
    }

    synchronized void stop(Progress progress) throws Exception {
        if (!isRunning()) return;
        progress.update(L.t("সার্ভার বন্ধ হচ্ছে…"));
        try {
            run(client("mariadb-admin", "shutdown"), null, null);
        } catch (Exception e) {
            // পাসওয়ার্ড না মিললে SIGTERM দিয়ে পরিষ্কারভাবে বন্ধ করা
            if (pidFile().exists()) {
                try {
                    Os.kill(Integer.parseInt(tail(pidFile(), 30).trim()), OsConstants.SIGTERM);
                } catch (Exception ignored) {
                    if (process != null) process.destroy();
                }
            } else if (process != null) {
                process.destroy();
            }
        }
        for (int i = 0; i < 120 && isRunning(); i++) Thread.sleep(500);
        if (isRunning()) throw new IOException(L.t("সার্ভার বন্ধ হয়নি"));
        process = null;
        progress.update(L.t("সার্ভার বন্ধ হয়েছে"));
    }

    // ---------- SQL ও টুল ----------
    private List<String> client(String tool, String... args) {
        List<String> cmd = new ArrayList<>(Arrays.asList(
                bin(tool).getPath(), "--no-defaults",
                "--socket=" + socket(), "--user=root",
                "--plugin-dir=" + new File(usr(), "lib/mariadb/plugin"),
                "--default-character-set=utf8mb4"));
        cmd.addAll(Arrays.asList(args));
        return cmd;
    }

    private void run(List<String> cmd, InputStream input, OutputStream output) throws Exception {
        File out = File.createTempFile("out", null, tmpDir());
        File err = File.createTempFile("err", null, tmpDir());
        try {
            ProcessBuilder pb = builder(cmd).redirectOutput(out).redirectError(err);
            pb.environment().put("MYSQL_PWD", password());
            Process p = pb.start();
            IOException writeError = null;
            try (OutputStream stdin = p.getOutputStream()) {
                if (input != null) copy(input, stdin);
            } catch (IOException e) {
                writeError = e;
            }
            int code = p.waitFor();
            if (code != 0) throw new IOException(tail(err, 3000) + tail(out, 1000));
            if (writeError != null) throw writeError;
            if (output != null) try (InputStream in = new FileInputStream(out)) { copy(in, output); }
        } finally {
            out.delete();
            err.delete();
        }
    }

    private String capture(List<String> cmd, String input) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        run(cmd, input == null ? null : new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)), out);
        return out.toString("UTF-8");
    }

    /** ট্যাব-বিভাজিত ফলাফল, প্রথম লাইনে কলামের নাম। */
    String query(String sql) throws Exception {
        return capture(client("mariadb", "--batch"), sql + "\n");
    }

    List<String> column(String sql) throws Exception {
        String[] lines = query(sql).split("\n");
        List<String> rows = new ArrayList<>();
        for (int i = 1; i < lines.length; i++) rows.add(lines[i]);
        return rows;
    }

    List<String> databases() throws Exception {
        List<String> list = column("SHOW DATABASES");
        list.removeAll(Arrays.asList("information_schema", "performance_schema", "mysql", "sys"));
        return list;
    }

    String maintenance(String action) throws Exception {
        if (action.equals("upgrade")) return capture(client("mariadb-upgrade", "--force"), null);
        return capture(client("mariadb-check", "--all-databases", "--" + action), null);
    }

    void export(List<String> databases, OutputStream target, boolean gzip) throws Exception {
        if (databases.isEmpty()) throw new IOException(L.t("এক্সপোর্ট করার মতো ডাটাবেস নেই"));
        List<String> cmd = client("mariadb-dump", "--single-transaction", "--routines",
                "--triggers", "--events", "--hex-blob", "--databases");
        cmd.addAll(databases);
        OutputStream out = gzip ? new GZIPOutputStream(target) : target;
        run(cmd, null, out);
        if (gzip) ((GZIPOutputStream) out).finish();
        out.flush();
    }

    /** বড় ফলাফল মেমরিতে না রেখে সরাসরি ফাইলে। */
    void queryToFile(String sql, File file) throws Exception {
        try (OutputStream out = new FileOutputStream(file)) {
            run(client("mariadb", "--batch", "--quick"),
                    new ByteArrayInputStream((sql + "\n").getBytes(StandardCharsets.UTF_8)), out);
        }
    }

    void exportTable(String database, String table, OutputStream out) throws Exception {
        run(client("mariadb-dump", "--single-transaction", "--hex-blob", "--triggers", database, table), null, out);
        out.flush();
    }

    /** .sql বা .sql.gz ইম্পোর্ট। database খালি হলে ফাইলের ভেতরের USE অনুযায়ী যাবে। */
    void importSql(InputStream source, String database) throws Exception {
        BufferedInputStream in = new BufferedInputStream(source);
        in.mark(2);
        boolean gzip = in.read() == 0x1f && in.read() == 0x8b;
        in.reset();
        List<String> cmd = client("mariadb");
        if (!database.isEmpty()) {
            query("CREATE DATABASE IF NOT EXISTS " + Sql.id(database));
            cmd.add("--database=" + database);
        }
        run(cmd, gzip ? new GZIPInputStream(in) : in, null);
    }

    File backupNow() throws Exception {
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
        File file = new File(backupDir(), "backup-" + stamp + ".sql.gz");
        boolean ok = false;
        try (OutputStream out = new FileOutputStream(file)) {
            export(databases(), out, true);
            ok = true;
        } finally {
            if (!ok) file.delete();
        }
        File[] all = backupDir().listFiles((d, n) -> n.startsWith("backup-") && n.endsWith(".sql.gz"));
        if (all != null) {
            Arrays.sort(all);
            for (int i = 0; i < all.length - prefs.getInt("keep", 7); i++) all[i].delete();
        }
        prefs.edit().putLong("lastBackup", System.currentTimeMillis()).apply();
        return file;
    }

    /** বর্তমান ডাটা নতুন (খালি) ফোল্ডারে কপি করে সেটিকে সক্রিয় করে। পুরোনোটি থেকে যায়। */
    synchronized void changeDataDir(File target, boolean copyData) throws IOException {
        if (isRunning()) throw new IOException(L.t("আগে সার্ভার বন্ধ করুন"));
        if (!target.isAbsolute()) throw new IOException(L.t("পূর্ণ পাথ দিন, যেমন /storage/emulated/0/MariaDB"));
        if (!target.isDirectory() && !target.mkdirs())
            throw new IOException(L.t("ফোল্ডার তৈরি করা যায়নি। স্টোরেজ পারমিশন আছে কিনা দেখুন।"));
        String[] content = target.list();
        if (content == null || !target.canWrite()) throw new IOException(L.t("ফোল্ডারে লেখার অনুমতি নেই"));
        File current = dataDir();
        if (copyData && current.isDirectory() && !current.equals(target)) {
            if (content.length > 0) throw new IOException(L.t("ডাটা কপি করতে হলে ফোল্ডারটি খালি হতে হবে"));
            if ((target.getCanonicalPath() + "/").startsWith(current.getCanonicalPath() + "/"))
                throw new IOException(L.t("বর্তমান ডাটা ফোল্ডারের ভেতরে রাখা যাবে না"));
            copyTree(current, target);
        }
        prefs.edit().putString("datadir", target.getPath()).apply();
    }

    void resetRootPassword(String password) throws IOException {
        prefs.edit().putString("password", password).apply();
        File marker = new File(dataDir(), ".root_ready");
        if (marker.exists() && !marker.delete()) throw new IOException(L.t("পাসওয়ার্ড রিসেট করা যায়নি"));
    }

    static boolean hasStorage(Context c) {
        return c.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == android.content.pm.PackageManager.PERMISSION_GRANTED
                && Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState());
    }

    static String lanAddresses() {
        StringBuilder b = new StringBuilder();
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces()))
                for (InetAddress a : Collections.list(n.getInetAddresses()))
                    if (a instanceof Inet4Address && !a.isLoopbackAddress())
                        b.append(a.getHostAddress()).append("  ");
        } catch (Exception ignored) { }
        return b.length() == 0 ? L.t("নেটওয়ার্ক নেই") : b.toString().trim();
    }

    // ---------- ফাইল ----------
    static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[65536];
        for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
    }

    private static void copyTree(File from, File to) throws IOException {
        if (from.isDirectory()) {
            if (!to.isDirectory() && !to.mkdirs()) throw new IOException(L.t("তৈরি করা যায়নি: ") + to);
            File[] children = from.listFiles();
            if (children == null) throw new IOException(L.t("পড়া যায়নি: ") + from);
            for (File c : children) copyTree(c, new File(to, c.getName()));
        } else {
            try (InputStream in = new FileInputStream(from); OutputStream out = new FileOutputStream(to)) {
                copy(in, out);
            }
        }
    }

    private static void delete(File f) {
        // symlink-এর ভেতরে ঢোকা হবে না
        boolean link;
        try { link = OsConstants.S_ISLNK(Os.lstat(f.getPath()).st_mode); }
        catch (Exception e) { return; }
        if (!link && f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) for (File c : children) delete(c);
        }
        f.delete();
    }

    static String tail(File f, int max) {
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            long start = Math.max(0, r.length() - max);
            r.seek(start);
            byte[] b = new byte[(int) (r.length() - start)];
            r.readFully(b);
            return new String(b, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    private static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[65536];
            for (int n; (n = in.read(buf)) > 0; ) md.update(buf, 0, n);
        }
        StringBuilder b = new StringBuilder();
        for (byte x : md.digest()) b.append(String.format(Locale.US, "%02x", x & 0xff));
        return b.toString();
    }
}
