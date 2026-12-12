package com.netscope.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.List;

/** Nicknames and first-seen dates, kept on the phone per network. */
final class Known {
    private final SharedPreferences prefs;
    private final boolean firstScan;
    private final String network;

    Known(Context c, NetInfo net) {
        prefs = c.getSharedPreferences("devices", Context.MODE_PRIVATE);
        network = net.bssid != null ? net.bssid : net.gateway;
        firstScan = !prefs.getBoolean("scanned:" + network, false);
    }

    void apply(List<Device> list) {
        for (Device d : list) {
            long seen = prefs.getLong("seen:" + network + ":" + d.key(), 0);
            d.firstSeen = seen;
            d.isNew = !firstScan && seen == 0 && !d.self && !d.router;
        }
    }

    void remember(List<Device> list) {
        SharedPreferences.Editor e = prefs.edit().putBoolean("scanned:" + network, true);
        for (Device d : list) {
            String k = "seen:" + network + ":" + d.key();
            if (!prefs.contains(k)) e.putLong(k, System.currentTimeMillis());
        }
        e.apply();
    }

    String nickname(Device d) {
        return prefs.getString("nick:" + network + ":" + d.key(), null);
    }

    void rename(Device d, String name) {
        String k = "nick:" + network + ":" + d.key();
        if (name.isEmpty()) prefs.edit().remove(k).apply();
        else prefs.edit().putString(k, name).apply();
    }
}
