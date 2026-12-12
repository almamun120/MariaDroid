package com.mariadroid.server;

import java.util.Locale;

/** ডাউনলোড/ইনস্টলের অগ্রগতি। সার্ভিস লেখে, স্ক্রিন ও নোটিফিকেশন পড়ে। */
final class InstallProgress {
    static final InstallProgress CURRENT = new InstallProgress();

    volatile boolean active, cancelled, installing;
    volatile String name = "", error = "";
    volatile int index, count;
    volatile long total, finished, current, currentSize, speed;
    private long windowStart, windowBytes;

    synchronized void start() {
        active = true;
        cancelled = installing = false;
        name = error = "";
        index = count = 0;
        total = finished = current = currentSize = speed = windowStart = windowBytes = 0;
    }

    void beginPackage(String name, int index, long size) {
        this.name = name;
        this.index = index;
        currentSize = size;
        current = 0;
        installing = false;
    }

    /** নেটওয়ার্ক থেকে n বাইট এলো; প্রতি সেকেন্ডে গতি হিসাব হয়। */
    void received(int n, long now) {
        current += n;
        if (windowStart == 0) windowStart = now;
        windowBytes += n;
        if (now - windowStart >= 1000) {
            speed = windowBytes * 1000 / (now - windowStart);
            windowStart = now;
            windowBytes = 0;
        }
    }

    void installingPackage() {
        current = currentSize;
        installing = true;
        speed = windowStart = windowBytes = 0;
    }

    void finishPackage() {
        finished += currentSize;
        current = 0;
    }

    int percent() { return total <= 0 ? 0 : (int) Math.min(100, (finished + current) * 100 / total); }

    int currentPercent() { return currentSize <= 0 ? 0 : (int) Math.min(100, current * 100 / currentSize); }

    /** বাকি সময় (সেকেন্ড); অজানা হলে -1। */
    long remainingSeconds() {
        return speed <= 0 ? -1 : Math.max(0, total - finished - current) / speed;
    }

    static String size(long bytes) {
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024));
    }

    static String time(long seconds) {
        return String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60);
    }
}
