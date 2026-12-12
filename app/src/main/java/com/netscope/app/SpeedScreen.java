package com.netscope.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

final class SpeedScreen extends Screen implements SpeedTest.Listener {
    private final DialView dial;
    private final TextView down, up, ping, jitter, go, history, via;
    private final GraphView graph;
    private final android.widget.ImageView logo;
    private final SharedPreferences prefs;
    private volatile SpeedTest test;

    SpeedScreen(MainActivity app) {
        super(app, "Speed test", "Download, upload and ping");
        prefs = app.getSharedPreferences("speed", Context.MODE_PRIVATE);

        LinearLayout who = Ui.row(app);
        who.setBackground(new Ui.Glass(app, 16));
        int pad = Ui.dp(app, 12);
        who.setPadding(pad, pad, pad, pad);
        logo = new android.widget.ImageView(app);
        who.addView(logo, new LinearLayout.LayoutParams(Ui.dp(app, 40), Ui.dp(app, 40)));
        via = Ui.strong(app, "", 15, Ui.TEXT);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(0, -2, 1);
        vp.leftMargin = Ui.dp(app, 12);
        who.addView(via, vp);
        body.addView(who, Ui.fill(app, 20));

        LinearLayout card = Ui.card(app);
        dial = new DialView(app);
        dial.set(0, "0", "Mbps", "Ready", Ui.ACCENT);
        card.addView(dial);
        LinearLayout stats = Ui.row(app);
        down = stat(stats, "Download, Mbps");
        up = stat(stats, "Upload, Mbps");
        ping = stat(stats, "Ping, ms");
        jitter = stat(stats, "Jitter, ms");
        card.addView(stats, Ui.fill(app, 12));
        graph = new GraphView(app, "Mbps", 0, 10);
        card.addView(graph, Ui.fill(app, 16));
        body.addView(card, Ui.fill(app, 12));

        go = Ui.button(app, "Start test", true);
        go.setOnClickListener(v -> toggle());
        body.addView(go, Ui.fill(app, 12));
        body.addView(Ui.text(app, "Runs against speed.cloudflare.com only when you tap. A fast connection can use several hundred MB, so be careful on mobile data.", 12, Ui.MUTED), Ui.fill(app, 12));

        LinearLayout past = Ui.card(app);
        past.addView(Ui.text(app, "Recent results, kept on this phone", 13, Ui.SECOND));
        history = Ui.text(app, "", 13, Ui.TEXT);
        past.addView(history, Ui.fill(app, 12));
        body.addView(past, Ui.fill(app, 16));
        showHistory();
    }

    @Override
    void shown() {
        android.graphics.Bitmap image = Provider.logo(app);
        logo.setImageBitmap(image);
        if (image == null) logo.setImageDrawable(new Art("router"));
        NetInfo n = NetInfo.read(app);
        String isp = Provider.saved(app).getString("name", null);
        via.setText((n.connected ? "Over Wi-Fi" : "Over mobile data") + (isp != null && n.connected ? " · " + isp : ""));
    }

    private TextView stat(LinearLayout parent, String label) {
        LinearLayout c = Ui.column(app);
        c.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        TextView v = Ui.strong(app, "–", 22, Ui.TEXT);
        c.addView(v);
        TextView l = Ui.text(app, label, 12, Ui.MUTED);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.topMargin = Ui.dp(app, 4);
        c.addView(l, p);
        parent.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
        return v;
    }

    private void toggle() {
        if (test != null) {
            release();
            finish("Stopped");
            return;
        }
        down.setText("–");
        up.setText("–");
        ping.setText("–");
        jitter.setText("–");
        graph.clear();
        go.setText("Stop");
        dial.set(0, "0", "Mbps", "Checking ping", Ui.ACCENT);
        dial.busy(true);
        app.keepAwake(true);
        final SpeedTest t = test = new SpeedTest();
        new Thread(() -> t.run(this)).start();
    }

    void release() {
        if (test != null) test.cancel();
        test = null;
    }

    private void finish(String caption) {
        test = null;
        go.setText("Start test");
        dial.busy(false);
        app.keepAwake(false);
        dial.set(0, "0", "Mbps", caption, Ui.ACCENT);
    }

    /** Log scale, so both 5 and 500 Mbps move the needle sensibly. */
    private static float level(double mbps) {
        return (float) (Math.log10(1 + mbps) / 3);
    }

    private static String number(double v) {
        return String.format(Locale.US, v < 100 ? "%.1f" : "%.0f", v);
    }

    private void ui(Runnable r) {
        SpeedTest current = test;
        post(() -> {
            if (current != null && current == test) r.run();
        });
    }

    @Override
    public void ping(int ms, int j) {
        ui(() -> {
            ping.setText(String.valueOf(ms));
            jitter.setText(String.valueOf(j));
        });
    }

    @Override
    public void speed(boolean upload, double mbps, float progress) {
        ui(() -> {
            dial.set(level(mbps), number(mbps), "Mbps", upload ? "Uploading" : "Downloading", Ui.ACCENT);
            (upload ? up : down).setText(number(mbps));
            if (upload) graph.addSecond((float) mbps);
            else graph.add((float) mbps);
        });
    }

    @Override
    public void done(double d, double u, int ms, long bytes) {
        ui(() -> {
            down.setText(number(d));
            up.setText(number(u));
            finish("Done, used " + bytes / 1_000_000 + " MB");
            dial.set(level(d), number(d), "Mbps down", "Done, used " + bytes / 1_000_000 + " MB", Ui.ACCENT);
            String line = new SimpleDateFormat("d MMM, HH:mm", Locale.US).format(new Date())
                + "   ↓ " + number(d) + "   ↑ " + number(u) + "   " + ms + " ms";
            String[] old = prefs.getString("history", "").split("\n");
            StringBuilder all = new StringBuilder(line);
            for (int i = 0; i < Math.min(4, old.length); i++) if (!old[i].isEmpty()) all.append('\n').append(old[i]);
            prefs.edit().putString("history", all.toString()).apply();
            showHistory();
        });
    }

    @Override
    public void failed(String why) {
        ui(() -> {
            finish("Failed");
            subtitle.setText(why);
        });
    }

    private void showHistory() {
        history.setText(prefs.getString("history", "No tests yet"));
    }
}
