package com.mariadroid.server;

import java.util.LinkedHashMap;
import java.util.Map;

/** my.cnf-এর সার্ভার সেকশনের অপশন পড়া। */
final class MyCnf {
    static String template() {
        return "# my.cnf\n"
            + "# " + L.t("এখানে যেকোনো MariaDB সার্ভার অপশন লিখতে পারেন।") + "\n"
            + "# " + L.t("লাইনের শুরুর # তুলে দিলে অপশনটি কার্যকর হবে।") + "\n"
            + "# " + L.t("এই ফাইলে যা লেখা থাকবে তা সেটিংস পেজের একই মানের চেয়ে অগ্রাধিকার পাবে।") + "\n"
            + "# " + L.t("datadir, basedir, socket, pid-file, tmpdir অ্যাপ নিজে ঠিক করে।") + "\n\n"
            + "[mysqld]\n"
            + "\n# --- " + L.t("সংযোগ") + " ---\n"
            + "# port = 3306\n# bind-address = 127.0.0.1\n# max_connections = 30\n# wait_timeout = 28800\n# max_allowed_packet = 16M\n"
            + "\n# --- " + L.t("অক্ষর ও ভাষা") + " ---\n"
            + "# character-set-server = utf8mb4\n# collation-server = utf8mb4_unicode_ci\n# default-time-zone = '+06:00'\n"
            + "\n# --- " + L.t("মেমরি") + " ---\n"
            + "# innodb_buffer_pool_size = 64M\n# key_buffer_size = 16M\n# tmp_table_size = 16M\n# max_heap_table_size = 16M\n# sort_buffer_size = 2M\n# table_open_cache = 200\n"
            + "\n# --- " + L.t("InnoDB সেটিংস") + " ---\n"
            + "# innodb_log_file_size = 48M\n# innodb_flush_log_at_trx_commit = 1\n# innodb_file_per_table = 1\n"
            + "\n# --- " + L.t("লগ") + " ---\n"
            + "# general_log = 1\n# general_log_file = general.log\n# slow_query_log = 1\n# slow_query_log_file = slow.log\n# long_query_time = 2\n"
            + "\n# --- " + L.t("অন্যান্য") + " ---\n"
            + "# sql_mode = STRICT_TRANS_TABLES,NO_ENGINE_SUBSTITUTION\n# lower_case_table_names = 1\n# event_scheduler = ON\n";
    }

    /** নাম থেকে মান; নামের '_' কে '-' ধরা হয়। */
    static Map<String, String> serverOptions(String text) {
        Map<String, String> result = new LinkedHashMap<>();
        boolean server = false;
        for (String raw : text.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#") || line.startsWith(";") || line.startsWith("!")) continue;
            if (line.startsWith("[")) {
                server = line.matches("\\[(mysqld|mariadbd|mariadb|server)(-[0-9.]+)?\\].*");
                continue;
            }
            if (!server) continue;
            int i = line.indexOf('=');
            String key = (i < 0 ? line : line.substring(0, i)).trim().replace('_', '-');
            if (key.startsWith("loose-")) key = key.substring(6);
            String value = i < 0 ? "" : line.substring(i + 1).replaceAll("\\s+#.*", "").trim();
            result.put(key, value.replaceAll("^[\"']|[\"']$", ""));
        }
        return result;
    }
}
