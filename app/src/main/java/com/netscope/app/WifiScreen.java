package com.netscope.app;

import android.Manifest;
import android.content.*;
import android.location.LocationManager;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiManager;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.*;

@SuppressWarnings("deprecation")
@android.annotation.SuppressLint("MissingPermission") // Checked before every call.
final class WifiScreen extends Screen {
    private final WifiManager wifi;
    private final ChannelView graph;
    private final TextView advice, action, scan;
    private final TextView[] bands = new TextView[3];
    private final LinearLayout list;
    private int band;
    private boolean registered, picked;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            render();
        }
    };

    WifiScreen(MainActivity app) {
        super(app, "Wi-Fi analyzer", "Networks and channels around you");
        wifi = (WifiManager) app.getApplicationContext().getSystemService(Context.WIFI_SERVICE);

        action = Ui.button(app, "", true);
        body.addView(action, Ui.fill(app, 20));

        LinearLayout chips = Ui.row(app);
        String[] names = {"2.4 GHz", "5 GHz", "6 GHz"};
        for (int i = 0; i < 3; i++) {
            final int index = i;
            bands[i] = Ui.button(app, names[i], false);
            bands[i].setOnClickListener(v -> {
                band = index;
                picked = true;
                render();
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) p.leftMargin = Ui.dp(app, 8);
            chips.addView(bands[i], p);
        }
        body.addView(chips, Ui.fill(app, 16));

        LinearLayout card = Ui.card(app);
        graph = new ChannelView(app);
        card.addView(graph);
        advice = Ui.text(app, "", 14, Ui.SECOND);
        card.addView(advice, Ui.fill(app, 16));
        body.addView(card, Ui.fill(app, 12));

        scan = Ui.button(app, "Scan networks", false);
        scan.setOnClickListener(v -> startScan());
        body.addView(scan, Ui.fill(app, 12));
        list = Ui.column(app);
        body.addView(list, Ui.fill(app, 4));
    }

    private boolean ready() {
        LocationManager lm = (LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
        boolean on = android.os.Build.VERSION.SDK_INT < 28 || lm.isLocationEnabled();
        if (!app.has(Manifest.permission.ACCESS_FINE_LOCATION)) {
            action.setText("Allow location to see networks");
            action.setOnClickListener(v -> app.askLocation());
        } else if (!on) {
            action.setText("Turn on location");
            action.setOnClickListener(v -> app.startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));
        } else if (!wifi.isWifiEnabled()) {
            action.setText("Turn on Wi-Fi");
            action.setOnClickListener(v -> app.startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)));
        } else {
            action.setVisibility(GONE);
            return true;
        }
        action.setVisibility(VISIBLE);
        return false;
    }

    @Override
    void shown() {
        if (!registered) {
            app.registerReceiver(receiver, new IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION));
            registered = true;
        }
        startScan();
    }

    @Override
    void hidden() {
        if (registered) app.unregisterReceiver(receiver);
        registered = false;
    }

    @Override
    void permissionsChanged() {
        if (getVisibility() == VISIBLE) startScan();
    }

    private void startScan() {
        if (ready()) {
            // Android allows about four scans every two minutes.
            boolean started = wifi.startScan();
            scan.setText(started ? "Scan networks" : "Android limits scans, showing last results");
        }
        render();
    }

    private static int centre(ScanResult r) {
        return r.channelWidth != ScanResult.CHANNEL_WIDTH_20MHZ && r.centerFreq0 > 0 ? r.centerFreq0 : r.frequency;
    }

    private static int width(ScanResult r) {
        int w = r.channelWidth;
        return w == 1 ? 40 : w == 2 ? 80 : w == 3 || w == 4 ? 160 : w == 5 ? 320 : 20;
    }

    private static String security(String caps) {
        if (caps.contains("SAE")) return caps.contains("PSK") ? "WPA2/WPA3" : "WPA3";
        if (caps.contains("RSN") || caps.contains("WPA2")) return "WPA2";
        if (caps.contains("WPA")) return "WPA";
        if (caps.contains("WEP")) return "WEP (weak)";
        if (caps.contains("OWE")) return "Enhanced open";
        return "Open";
    }

    private static int bandOf(int f) {
        return f < 3000 ? 0 : f < 5925 ? 1 : 2;
    }

    private void render() {
        List<ScanResult> results = new ArrayList<>();
        if (app.has(Manifest.permission.ACCESS_FINE_LOCATION)) results.addAll(wifi.getScanResults());
        Collections.sort(results, (a, b) -> b.level - a.level);
        NetInfo me = NetInfo.read(app);
        if (!picked && me.frequency > 0) band = bandOf(me.frequency);

        for (int i = 0; i < 3; i++) bands[i].setTextColor(i == band ? Ui.ACCENT : Ui.MUTED);

        List<ChannelView.Hump> humps = new ArrayList<>();
        list.removeAllViews();
        for (ScanResult r : results) {
            if (bandOf(r.frequency) != band) continue;
            String name = r.SSID == null || r.SSID.isEmpty() ? "Hidden network" : r.SSID;
            boolean mine = me.ssid != null && me.ssid.equals(r.SSID) && me.frequency == r.frequency;
            humps.add(new ChannelView.Hump(centre(r), width(r), r.level, name, mine));

            LinearLayout box = Ui.card(app);
            int p = Ui.dp(app, 16);
            box.setPadding(p, p, p, p);
            LinearLayout head = Ui.row(app);
            head.addView(Ui.strong(app, mine ? name + "  (yours)" : name, 15, mine ? Ui.ACCENT : Ui.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
            head.addView(Ui.strong(app, r.level + " dBm", 14, NetInfo.color(r.level)));
            box.addView(head);
            box.addView(Ui.text(app, "Channel " + NetInfo.channel(r.frequency) + " · " + width(r) + " MHz · " + security(r.capabilities), 13, Ui.SECOND), Ui.fill(app, 8));
            String maker = Oui.maker(app, r.BSSID);
            android.widget.ProgressBar strength = new android.widget.ProgressBar(app, null, android.R.attr.progressBarStyleHorizontal);
            strength.setProgress(Math.round(NetInfo.strength(r.level) * 100));
            strength.setProgressTintList(android.content.res.ColorStateList.valueOf(NetInfo.color(r.level)));
            box.addView(strength, Ui.fill(app, 8));
            String standard = null;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                int t = r.getWifiStandard();
                standard = t == 4 ? "Wi-Fi 4" : t == 5 ? "Wi-Fi 5" : t == 6 ? "Wi-Fi 6" : t == 8 ? "Wi-Fi 7" : null;
            }
            double metres = Math.pow(10, (27.55 - 20 * Math.log10(r.frequency) - r.level) / 20.0);
            box.addView(Ui.text(app, (maker != null ? "Router by " + maker : "Router maker unknown") + (standard != null ? " · " + standard : ""), 13, Ui.SECOND), Ui.fill(app, 8));
            box.addView(Ui.text(app, r.BSSID + " · " + r.frequency + " MHz · roughly " + Math.max(1, Math.round(metres)) + " m in open air", 12, Ui.MUTED), Ui.fill(app, 4));
            list.addView(box, Ui.fill(app, 8));
        }
        graph.set(band, humps);
        advice.setText(advise(humps));
    }

    private String advise(List<ChannelView.Hump> humps) {
        if (!app.has(Manifest.permission.ACCESS_FINE_LOCATION)) return "Allow location to see the channel graph.";
        if (humps.isEmpty()) return "No networks seen on this band yet.";
        int[] options = band == 0 ? new int[]{1, 6, 11} : band == 1 ? new int[]{36, 40, 44, 48, 149, 153, 157, 161} : new int[]{5, 21, 37, 53, 69, 85};
        int best = options[0];
        double least = Double.MAX_VALUE;
        for (int ch : options) {
            int f = band == 0 ? 2407 + ch * 5 : band == 1 ? 5000 + ch * 5 : 5950 + ch * 5;
            double load = 0;
            for (ChannelView.Hump h : humps) {
                // Your own network does not count against a channel.
                if (!h.mine && Math.abs(h.center - f) < (h.width + 20) / 2) load += Math.pow(10, h.rssi / 20.0);
            }
            if (load < least) {
                least = load;
                best = ch;
            }
        }
        return humps.size() + (humps.size() == 1 ? " network" : " networks") + " on this band. Least crowded channel: " + best + ".";
    }
}
