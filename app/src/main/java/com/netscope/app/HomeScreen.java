package com.netscope.app;

import android.Manifest;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.Build;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class HomeScreen extends Screen {
    private final TextView name, summary, signal, quality, routerMaker;
    private final GraphView signalGraph, pingGraph;
    private final TextView routerPing, netPing, netToggle;
    private final TextView band, channel, standard, security, rx, tx, bssid, ip, ip6, gateway, dns, mask;
    private final TextView provider, publicIp, org, asn, place, lookup, allow;
    private final ImageView logo;
    private final Runnable tick = this::refresh;
    private boolean looking, internetPing, pinging, visible;

    HomeScreen(MainActivity app) {
        super(app, "NetScope", "Overview");

        LinearLayout hero = Ui.card(app);
        LinearLayout head = Ui.row(app);
        head.addView(Art.view(app, "router"), new LinearLayout.LayoutParams(Ui.dp(app, 72), Ui.dp(app, 72)));
        LinearLayout words = Ui.column(app);
        name = Ui.strong(app, "Wi-Fi", 20, Ui.TEXT);
        words.addView(name);
        summary = Ui.text(app, "", 13, Ui.SECOND);
        words.addView(summary, Ui.fill(app, 8));
        routerMaker = Ui.text(app, "", 13, Ui.MUTED);
        words.addView(routerMaker, Ui.fill(app, 4));
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(0, -2, 1);
        wp.leftMargin = Ui.dp(app, 16);
        head.addView(words, wp);
        hero.addView(head);
        LinearLayout level = Ui.row(app);
        signal = Ui.text(app, "–", 40, Ui.TEXT);
        level.addView(signal);
        quality = Ui.strong(app, "", 14, Ui.ACCENT);
        LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(-2, -2);
        qp.leftMargin = Ui.dp(app, 12);
        level.addView(quality, qp);
        hero.addView(level, Ui.fill(app, 20));
        signalGraph = new GraphView(app, "dBm", -95, -30);
        hero.addView(signalGraph, Ui.fill(app, 12));
        body.addView(hero, Ui.fill(app, 20));

        allow = Ui.button(app, "Allow location to show Wi-Fi details", true);
        allow.setOnClickListener(v -> app.askLocation());
        body.addView(allow, Ui.fill(app, 12));

        body.addView(Ui.heading(app, "Internet provider"), Ui.fill(app, 24));
        LinearLayout isp = Ui.card(app);
        LinearLayout who = Ui.row(app);
        logo = new ImageView(app);
        logo.setContentDescription("Provider logo");
        who.addView(logo, new LinearLayout.LayoutParams(Ui.dp(app, 56), Ui.dp(app, 56)));
        provider = Ui.strong(app, "Not looked up", 20, Ui.TEXT);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(0, -2, 1);
        pp.leftMargin = Ui.dp(app, 16);
        who.addView(provider, pp);
        isp.addView(who);
        publicIp = Ui.line(isp, "Public IP");
        org = Ui.line(isp, "Organisation");
        asn = Ui.line(isp, "Network number");
        place = Ui.line(isp, "Approximate area");
        lookup = Ui.button(app, "Find my provider", false);
        lookup.setOnClickListener(v -> findProvider());
        isp.addView(lookup, Ui.fill(app, 12));
        isp.addView(Ui.text(app, "Asks ipwho.is, then fetches the logo from the provider's website", 12, Ui.MUTED), Ui.fill(app, 12));
        body.addView(isp, Ui.fill(app, 12));

        body.addView(Ui.heading(app, "Latency"), Ui.fill(app, 24));
        LinearLayout lat = Ui.card(app);
        routerPing = Ui.strong(app, "Router  –", 14, Ui.ACCENT);
        lat.addView(routerPing);
        netPing = Ui.strong(app, "Internet  off", 14, Ui.UP);
        lat.addView(netPing, Ui.fill(app, 4));
        pingGraph = new GraphView(app, "ms", 0, 20);
        lat.addView(pingGraph, Ui.fill(app, 12));
        netToggle = Ui.button(app, "Also ping the internet (1.1.1.1)", false);
        netToggle.setOnClickListener(v -> {
            internetPing = !internetPing;
            netToggle.setText(internetPing ? "Stop pinging the internet" : "Also ping the internet (1.1.1.1)");
            if (!internetPing) netPing.setText("Internet  off");
        });
        lat.addView(netToggle, Ui.fill(app, 12));
        body.addView(lat, Ui.fill(app, 12));

        body.addView(Ui.heading(app, "Wi-Fi details"), Ui.fill(app, 24));
        LinearLayout radio = Ui.table(app);
        band = Ui.line(radio, "Band");
        channel = Ui.line(radio, "Channel");
        standard = Ui.line(radio, "Standard");
        security = Ui.line(radio, "Security");
        rx = Ui.line(radio, "Receive rate");
        tx = Ui.line(radio, "Send rate");
        bssid = Ui.line(radio, "Access point MAC");
        body.addView(radio, Ui.fill(app, 12));

        body.addView(Ui.heading(app, "Addresses"), Ui.fill(app, 24));
        LinearLayout net = Ui.table(app);
        ip = Ui.line(net, "This phone");
        ip6 = Ui.line(net, "IPv6");
        gateway = Ui.line(net, "Router");
        dns = Ui.line(net, "DNS");
        mask = Ui.line(net, "Subnet mask");
        body.addView(net, Ui.fill(app, 12));

        TextView tools = Ui.button(app, "Network tools", false);
        tools.setOnClickListener(v -> app.open(new ToolsScreen(app, null, null)));
        body.addView(tools, Ui.fill(app, 24));
        showProvider();
    }

    @Override
    void shown() {
        visible = true;
        removeCallbacks(tick);
        refresh();
    }

    @Override
    void hidden() {
        visible = false;
        removeCallbacks(tick);
    }

    @Override
    void permissionsChanged() {
        if (visible) refresh();
    }

    private static String or(String s) {
        return s == null || s.isEmpty() ? "–" : s;
    }

    private void refresh() {
        removeCallbacks(tick);
        NetInfo n = NetInfo.read(app);
        allow.setVisibility(app.has(Manifest.permission.ACCESS_FINE_LOCATION) ? GONE : VISIBLE);
        name.setText(!n.connected ? "Not on Wi-Fi" : n.ssid != null ? n.ssid : "Wi-Fi");
        summary.setText(!n.connected ? "Connect to see live details" : (n.standard != null ? n.standard + " · " : "")
            + NetInfo.band(n.frequency) + " · " + n.linkMbps + " Mbps");
        String maker = Oui.maker(app, n.bssid);
        routerMaker.setText(maker != null ? "Router by " + maker : n.gateway != null ? "Router " + n.gateway : "");
        signal.setText(n.connected ? n.rssi + " dBm" : "–");
        quality.setText(n.connected ? NetInfo.quality(n.rssi) : "");
        quality.setTextColor(NetInfo.color(n.rssi));
        if (n.connected) signalGraph.add(n.rssi);
        band.setText(n.frequency > 0 ? NetInfo.band(n.frequency) : "–");
        channel.setText(n.frequency > 0 ? NetInfo.channel(n.frequency) + "  (" + n.frequency + " MHz)" : "–");
        standard.setText(or(n.standard));
        security.setText(or(n.security));
        rx.setText(n.rxMbps > 0 ? n.rxMbps + " Mbps" : "–");
        tx.setText(n.txMbps > 0 ? n.txMbps + " Mbps" : "–");
        bssid.setText(or(n.bssid));
        ip.setText(or(n.ip));
        ip6.setText(or(n.ipv6));
        gateway.setText(or(n.gateway));
        dns.setText(or(n.dns));
        mask.setText(or(n.mask));
        ping(n.gateway);
        postDelayed(tick, 1500);
    }

    private void ping(String router) {
        if (pinging) return;
        pinging = true;
        final boolean internet = internetPing;
        new Thread(() -> {
            Ping local = router == null ? null : Ping.once(router, 64);
            Ping out = internet ? Ping.once("1.1.1.1", 64) : null;
            post(() -> {
                pinging = false;
                if (local != null) {
                    routerPing.setText("Router  " + (local.reached ? local.ms + " ms" : "no answer"));
                    if (local.reached) pingGraph.add(local.ms);
                }
                if (out != null && internetPing) {
                    netPing.setText("Internet  " + (out.reached ? out.ms + " ms" : "no answer"));
                    if (out.reached) pingGraph.addSecond(out.ms);
                }
            });
        }).start();
    }

    private void showProvider() {
        SharedPreferences s = Provider.saved(app);
        Bitmap image = Provider.logo(app);
        logo.setImageBitmap(image);
        if (image == null) logo.setImageDrawable(new Art("router"));
        String n = s.getString("name", null);
        if (n == null) return;
        provider.setText(n);
        publicIp.setText(or(s.getString("ip", "")));
        org.setText(or(s.getString("org", "")));
        asn.setText(or(s.getString("asn", "")));
        place.setText(or(s.getString("place", "")));
        lookup.setText("Refresh");
    }

    private void findProvider() {
        if (looking) return;
        looking = true;
        lookup.setText("Looking up…");
        new Thread(() -> {
            boolean ok = Provider.refresh(app.getApplicationContext());
            post(() -> {
                looking = false;
                showProvider();
                if (ok) Ui.enter(logo, 0);
                else lookup.setText("Lookup failed, try again");
            });
        }).start();
    }
}
