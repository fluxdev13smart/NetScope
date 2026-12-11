package com.netscope.app;

import android.Manifest;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Scanner;

final class HomeScreen extends Screen {
    private final DialView dial;
    private final TextView band, channel, link, standard, ip, gateway, dns, mask;
    private final TextView provider, publicIp, place, lookup, allow;
    private final Runnable tick = this::refresh;
    private boolean looking;

    HomeScreen(MainActivity app) {
        super(app, "NetScope", "Your connection");

        LinearLayout hero = Ui.card(app);
        dial = new DialView(app);
        hero.addView(dial);
        body.addView(hero, Ui.fill(app, 20));

        allow = Ui.button(app, "Allow location to show the Wi-Fi name", false);
        allow.setOnClickListener(v -> app.askLocation());
        body.addView(allow, Ui.fill(app, 12));

        LinearLayout radio = Ui.card(app);
        radio.setPadding(radio.getPaddingLeft(), Ui.dp(app, 4), radio.getPaddingRight(), Ui.dp(app, 4));
        band = Ui.line(radio, "Band");
        channel = Ui.line(radio, "Channel");
        link = Ui.line(radio, "Link speed");
        standard = Ui.line(radio, "Standard");
        body.addView(radio, Ui.fill(app, 12));

        LinearLayout net = Ui.card(app);
        net.setPadding(net.getPaddingLeft(), Ui.dp(app, 4), net.getPaddingRight(), Ui.dp(app, 4));
        ip = Ui.line(net, "This phone");
        gateway = Ui.line(net, "Router");
        dns = Ui.line(net, "DNS");
        mask = Ui.line(net, "Subnet mask");
        body.addView(net, Ui.fill(app, 12));

        LinearLayout isp = Ui.card(app);
        isp.addView(Ui.text(app, "Internet provider", 13, Ui.SECOND));
        provider = Ui.strong(app, "Not looked up", 20, Ui.TEXT);
        isp.addView(provider, Ui.fill(app, 8));
        publicIp = Ui.text(app, "", 14, Ui.SECOND);
        isp.addView(publicIp, Ui.fill(app, 8));
        place = Ui.text(app, "Asks ipwho.is, which sees your public IP address", 13, Ui.MUTED);
        isp.addView(place, Ui.fill(app, 8));
        lookup = Ui.button(app, "Find my provider", true);
        lookup.setOnClickListener(v -> findProvider());
        isp.addView(lookup, Ui.fill(app, 16));
        body.addView(isp, Ui.fill(app, 12));
    }

    @Override
    void shown() {
        removeCallbacks(tick);
        refresh();
    }

    @Override
    void hidden() {
        removeCallbacks(tick);
    }

    @Override
    void permissionsChanged() {
        refresh();
    }

    private void refresh() {
        removeCallbacks(tick);
        NetInfo n = NetInfo.read(app);
        allow.setVisibility(app.has(Manifest.permission.ACCESS_FINE_LOCATION) ? GONE : VISIBLE);
        if (n.connected) {
            subtitle.setText(n.ssid != null ? "Connected to " + n.ssid : "Connected to Wi-Fi");
            dial.set(NetInfo.strength(n.rssi), String.valueOf(n.rssi), "dBm signal",
                NetInfo.quality(n.rssi), NetInfo.color(n.rssi));
        } else {
            subtitle.setText("Not connected to Wi-Fi");
            dial.set(0, "–", "dBm signal", "No Wi-Fi", Ui.MUTED);
        }
        band.setText(n.frequency > 0 ? NetInfo.band(n.frequency) : "–");
        channel.setText(n.frequency > 0 ? NetInfo.channel(n.frequency) + "  (" + n.frequency + " MHz)" : "–");
        link.setText(n.linkMbps > 0 ? n.linkMbps + " Mbps" : "–");
        standard.setText(n.standard != null ? n.standard : "–");
        ip.setText(n.ip != null ? n.ip : "–");
        gateway.setText(n.gateway != null ? n.gateway : "–");
        dns.setText(n.dns != null ? n.dns : "–");
        mask.setText(n.mask != null ? n.mask : "–");
        postDelayed(tick, 2000);
    }

    private void findProvider() {
        if (looking) return;
        looking = true;
        lookup.setText("Looking up…");
        new Thread(() -> {
            String isp = null, address = "", where = "";
            try {
                HttpURLConnection con = (HttpURLConnection) new URL("https://ipwho.is/").openConnection();
                con.setConnectTimeout(8000);
                con.setReadTimeout(8000);
                try (InputStream in = con.getInputStream()) {
                    JSONObject o = new JSONObject(new Scanner(in, "UTF-8").useDelimiter("\\A").next());
                    if (o.optBoolean("success", true)) {
                        JSONObject link = o.optJSONObject("connection");
                        isp = link == null ? null : link.optString("isp", null);
                        address = o.optString("ip");
                        where = o.optString("city") + ", " + o.optString("country");
                    }
                }
            } catch (Exception ignored) {
                // Reported below as a failed lookup.
            }
            final String name = isp, a = address, w = where;
            post(() -> {
                looking = false;
                lookup.setText(name == null ? "Try again" : "Look up again");
                provider.setText(name == null ? "Lookup failed" : name);
                publicIp.setText(name == null ? "Check your internet connection" : "Public IP " + a);
                place.setText(name == null ? "" : "Approximate area: " + w);
                Ui.enter(provider, 0);
            });
        }).start();
    }
}
