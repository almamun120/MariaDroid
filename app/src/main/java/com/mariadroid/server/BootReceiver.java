package com.mariadroid.server;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        Server s = Server.get(context);
        if (s.prefs.getBoolean("boot", false) && s.installed()) ServerService.send(context, ServerService.START);
    }
}
