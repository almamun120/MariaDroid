package com.mariadroid.server;

import android.app.*;
import android.content.Context;
import android.content.Intent;
import android.os.*;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** সার্ভারকে ব্যাকগ্রাউন্ডে চালু রাখে এবং অটো ব্যাকআপ নেয়। */
public class ServerService extends Service {
    static final String START = "start", STOP = "stop", RESTART = "restart",
            INSTALL = "install", CANCEL = "cancel";
    static volatile String status = "";
    static volatile boolean busy;

    private static final String CHANNEL = "server";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock wakeLock;

    private final Runnable watch = new Runnable() {
        @Override public void run() {
            worker.execute(() -> {
                Server s = Server.get(ServerService.this);
                if (!s.isRunning()) {
                    status = L.t("সার্ভার অপ্রত্যাশিতভাবে বন্ধ হয়েছে, লগ দেখুন");
                    finish();
                    return;
                }
                long hours = s.prefs.getInt("autoBackupHours", 0);
                if (hours > 0 && System.currentTimeMillis() - s.prefs.getLong("lastBackup", 0) >= hours * 3600_000L) {
                    try { s.backupNow(); } catch (Exception e) { status = L.t("অটো ব্যাকআপ ব্যর্থ: ") + e.getMessage(); }
                }
            });
            handler.postDelayed(this, 60_000);
        }
    };

    static void send(Context c, String action) {
        busy = true;
        c.startForegroundService(new Intent(c, ServerService.class).setAction(action));
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        final String action = intent == null || intent.getAction() == null ? START : intent.getAction();
        if (action.equals(CANCEL)) {
            InstallProgress.CURRENT.cancelled = true;
            return START_NOT_STICKY;
        }
        startForeground(1, notification(L.t("MariaDB সার্ভার")));
        // ডাউনলোড চলাকালে চালু/বন্ধের অনুরোধ নেওয়া হবে না
        if (!action.equals(INSTALL) && InstallProgress.CURRENT.active) return START_NOT_STICKY;
        final Server s = Server.get(this);
        busy = true;
        worker.execute(() -> {
            try {
                if (action.equals(INSTALL)) {
                    install(s);
                    return;
                }
                if (!action.equals(START)) s.stop(m -> status = m);
                if (!action.equals(STOP)) {
                    lock(s.prefs.getBoolean("wakelock", true));
                    s.start(m -> status = m);
                    getSystemService(NotificationManager.class)
                            .notify(1, notification(L.t("চালু আছে — পোর্ট ") + s.port()));
                    handler.removeCallbacks(watch);
                    handler.postDelayed(watch, 60_000);
                } else {
                    finish();
                }
            } catch (Exception e) {
                status = L.t("ত্রুটি: ") + e.getMessage();
                if (!s.isRunning()) finish();
            } finally {
                busy = false;
            }
        });
        return action.equals(INSTALL) ? START_NOT_STICKY : START_STICKY;
    }

    private final Runnable showProgress = new Runnable() {
        @Override public void run() {
            InstallProgress p = InstallProgress.CURRENT;
            if (!p.active) return;
            PendingIntent cancel = PendingIntent.getService(ServerService.this, 2,
                    new Intent(ServerService.this, ServerService.class).setAction(CANCEL),
                    PendingIntent.FLAG_IMMUTABLE);
            getSystemService(NotificationManager.class).notify(1, new Notification.Builder(ServerService.this, CHANNEL)
                    .setSmallIcon(R.drawable.ic_db)
                    .setContentTitle("MariaDroid — " + p.percent() + "%")
                    .setContentText(status)
                    .setProgress(100, p.percent(), p.total == 0)
                    .addAction(new Notification.Action.Builder(null, L.t("বাতিল"), cancel).build())
                    .setOnlyAlertOnce(true)
                    .setOngoing(true)
                    .build());
            handler.postDelayed(this, 1000);
        }
    };

    private void install(Server s) throws Exception {
        boolean running = s.isRunning();
        String result = L.t("ইনস্টল সম্পন্ন");
        try {
            if (!running) lock(true);
            handler.post(showProgress);
            s.install(m -> status = m);
        } catch (Exception e) {
            result = e.getMessage();
            throw e;
        } finally {
            handler.removeCallbacks(showProgress);
            NotificationManager manager = getSystemService(NotificationManager.class);
            manager.notify(2, new Notification.Builder(this, CHANNEL)
                    .setSmallIcon(R.drawable.ic_db)
                    .setContentTitle("MariaDroid")
                    .setContentText(result)
                    .setAutoCancel(true)
                    .build());
            if (!running) finish();
            else manager.notify(1, notification(L.t("চালু আছে — পোর্ট ") + s.port()));
        }
    }

    private Notification notification(String text) {
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, L.t("সার্ভার"), NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, ServerService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_db)
                .setContentTitle("MariaDroid")
                .setContentText(text)
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, L.t("বন্ধ করুন"), stop).build())
                .setOngoing(true)
                .build();
    }

    private void lock(boolean on) {
        if (on && wakeLock == null) {
            wakeLock = getSystemService(PowerManager.class)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mariadroid:server");
            wakeLock.acquire();
        }
    }

    private void finish() {
        handler.removeCallbacks(watch);
        if (wakeLock != null) { wakeLock.release(); wakeLock = null; }
        stopForeground(true);
        stopSelf();
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(watch);
        if (wakeLock != null) wakeLock.release();
        worker.shutdown();
        super.onDestroy();
    }
}
