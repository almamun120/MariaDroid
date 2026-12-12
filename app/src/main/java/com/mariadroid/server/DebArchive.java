package com.mariadroid.server;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** .deb (ar) ও tar পড়ার ছোট পার্সার। Android-এর উপর নির্ভরশীল নয়। */
final class DebArchive {
    interface Sink {
        void directory(String path) throws IOException;
        void file(String path, InputStream data, int mode) throws IOException;
        void symlink(String path, String target) throws IOException;
        void hardlink(String path, String target) throws IOException;
    }

    /** ar আর্কাইভ থেকে data.tar.xz অংশটুকু ফেরত দেয়। */
    static InputStream dataMember(InputStream raw) throws IOException {
        DataInputStream in = new DataInputStream(raw);
        byte[] magic = new byte[8];
        in.readFully(magic);
        if (!new String(magic, StandardCharsets.US_ASCII).equals("!<arch>\n"))
            throw new IOException(L.t("সঠিক .deb ফাইল নয়"));
        byte[] header = new byte[60];
        while (true) {
            in.readFully(header);
            String name = new String(header, 0, 16, StandardCharsets.US_ASCII).trim();
            long size = Long.parseLong(new String(header, 48, 10, StandardCharsets.US_ASCII).trim());
            if (name.startsWith("data.tar")) {
                if (!name.startsWith("data.tar.xz")) throw new IOException(L.t("অজানা কম্প্রেশন: ") + name);
                return new Limited(in, size);
            }
            skipFully(in, size + (size & 1));
        }
    }

    static void untar(InputStream in, Sink sink) throws IOException {
        byte[] h = new byte[512];
        String longName = null, longLink = null;
        while (readBlock(in, h)) {
            if (h[0] == 0) break;
            long size = number(h, 124, 12);
            int mode = (int) number(h, 100, 8);
            char type = (char) h[156];
            long padding = (512 - size % 512) % 512;

            if (type == 'L' || type == 'K' || type == 'x' || type == 'g') {
                if (size > 1 << 20) throw new IOException(L.t("tar হেডার অস্বাভাবিক বড়"));
                byte[] b = new byte[(int) size];
                new DataInputStream(in).readFully(b);
                skipFully(in, padding);
                if (type == 'L') longName = cString(b, 0, b.length);
                else if (type == 'K') longLink = cString(b, 0, b.length);
                else if (type == 'x') {
                    for (String line : new String(b, StandardCharsets.UTF_8).split("\n")) {
                        String kv = line.substring(line.indexOf(' ') + 1);
                        if (kv.startsWith("path=")) longName = kv.substring(5);
                        if (kv.startsWith("linkpath=")) longLink = kv.substring(9);
                    }
                }
                continue;
            }

            String name = longName;
            if (name == null) {
                name = cString(h, 0, 100);
                String prefix = cString(h, 345, 155);
                if (cString(h, 257, 6).equals("ustar") && !prefix.isEmpty()) name = prefix + "/" + name;
            }
            String link = longLink != null ? longLink : cString(h, 157, 100);
            longName = longLink = null;

            Limited body = new Limited(in, size);
            if (type == '5') sink.directory(name);
            else if (type == '2') sink.symlink(name, link);
            else if (type == '1') sink.hardlink(name, link);
            else if (type == '0' || type == 0) sink.file(name, body, mode);
            body.drain();
            skipFully(in, padding);
        }
    }

    private static boolean readBlock(InputStream in, byte[] b) throws IOException {
        int off = 0;
        while (off < b.length) {
            int n = in.read(b, off, b.length - off);
            if (n < 0) {
                if (off == 0) return false;
                throw new EOFException(L.t("অসম্পূর্ণ tar"));
            }
            off += n;
        }
        return true;
    }

    private static String cString(byte[] b, int off, int len) {
        int end = off;
        while (end < off + len && b[end] != 0) end++;
        return new String(b, off, end - off, StandardCharsets.UTF_8);
    }

    private static long number(byte[] b, int off, int len) {
        if ((b[off] & 0x80) != 0) {
            long v = b[off] & 0x7f;
            for (int i = 1; i < len; i++) v = (v << 8) | (b[off + i] & 0xff);
            return v;
        }
        String s = cString(b, off, len).trim();
        return s.isEmpty() ? 0 : Long.parseLong(s, 8);
    }

    private static void skipFully(InputStream in, long n) throws IOException {
        byte[] buf = new byte[8192];
        while (n > 0) {
            int r = in.read(buf, 0, (int) Math.min(n, buf.length));
            if (r < 0) throw new EOFException();
            n -= r;
        }
    }

    private static final class Limited extends InputStream {
        private final InputStream in;
        private long left;
        Limited(InputStream in, long size) { this.in = in; this.left = size; }
        @Override public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 0xff;
        }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            if (left <= 0) return -1;
            int n = in.read(b, off, (int) Math.min(len, left));
            if (n < 0) throw new EOFException(L.t("অসম্পূর্ণ আর্কাইভ"));
            left -= n;
            return n;
        }
        void drain() throws IOException {
            byte[] buf = new byte[8192];
            while (read(buf, 0, buf.length) >= 0) { /* বাকি অংশ ফেলে দেওয়া */ }
        }
    }
}
