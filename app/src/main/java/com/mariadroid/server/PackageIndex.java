package com.mariadroid.server;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Termux apt রিপোজিটরির Packages ফাইল পার্স ও ডিপেন্ডেন্সি বের করা। */
final class PackageIndex {
    static final class Pkg {
        String name, version, depends = "", provides = "", filename, sha256;
        long size;
    }

    final Map<String, Pkg> packages = new HashMap<>();
    private final Map<String, Pkg> virtual = new HashMap<>();

    static PackageIndex parse(InputStream in) throws IOException {
        PackageIndex index = new PackageIndex();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        Pkg p = new Pkg();
        String line;
        while ((line = r.readLine()) != null) {
            if (line.isEmpty()) { index.add(p); p = new Pkg(); continue; }
            int i = line.indexOf(": ");
            if (i < 0 || line.startsWith(" ")) continue;
            String key = line.substring(0, i), value = line.substring(i + 2).trim();
            switch (key) {
                case "Package": p.name = value; break;
                case "Version": p.version = value; break;
                case "Depends": p.depends = value; break;
                case "Provides": p.provides = value; break;
                case "Filename": p.filename = value; break;
                case "SHA256": p.sha256 = value; break;
                case "Size": p.size = Long.parseLong(value); break;
                default: break;
            }
        }
        index.add(p);
        return index;
    }

    private void add(Pkg p) {
        if (p.name == null || p.filename == null) return;
        packages.put(p.name, p);
        for (String v : p.provides.split(",")) {
            String n = bare(v);
            if (!n.isEmpty()) virtual.put(n, p);
        }
    }

    private static String bare(String dep) {
        return dep.replaceAll("\\(.*?\\)", "").replaceAll(":.*", "").trim();
    }

    /** root প্যাকেজ ও তার সব ডিপেন্ডেন্সি। */
    List<Pkg> resolve(String root) throws IOException {
        LinkedHashMap<String, Pkg> result = new LinkedHashMap<>();
        Deque<String> queue = new ArrayDeque<>();
        queue.add(root);
        while (!queue.isEmpty()) {
            String want = queue.poll();
            Pkg p = packages.containsKey(want) ? packages.get(want) : virtual.get(want);
            if (p == null) throw new IOException(L.t("প্যাকেজ পাওয়া যায়নি: ") + want);
            if (result.containsKey(p.name)) continue;
            result.put(p.name, p);
            for (String group : p.depends.split(",")) {
                String first = bare(group.split("\\|")[0]);
                if (!first.isEmpty()) queue.add(first);
            }
        }
        return new ArrayList<>(result.values());
    }
}
