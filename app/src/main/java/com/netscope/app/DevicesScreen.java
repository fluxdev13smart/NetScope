package com.netscope.app;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.content.res.ColorStateList;

import java.util.*;

final class DevicesScreen extends Screen implements LanScanner.Listener {
    private final TextView count, scan, hint;
    private final ProgressBar bar;
    private final LinearLayout list;
    private final Map<String, View> rows = new HashMap<>();
    private final Set<String> open = new HashSet<>();
    private LanScanner scanner;
    private boolean started;

    DevicesScreen(MainActivity app) {
        super(app, "Devices", "Who is on your Wi-Fi");

        LinearLayout top = Ui.card(app);
        count = Ui.text(app, "0", 48, Ui.TEXT);
        top.addView(count);
        hint = Ui.text(app, "devices found", 14, Ui.SECOND);
        top.addView(hint, Ui.fill(app, 4));
        bar = new ProgressBar(app, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(254);
        bar.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        top.addView(bar, Ui.fill(app, 12));
        scan = Ui.button(app, "Scan again", true);
        scan.setOnClickListener(v -> start());
        top.addView(scan, Ui.fill(app, 12));
        body.addView(top, Ui.fill(app, 20));

        list = Ui.column(app);
        body.addView(list, Ui.fill(app, 4));
        body.addView(Ui.text(app, "Some devices sleep or block probes, so the list can miss a few. Android does not let apps read other devices' MAC addresses.", 12, Ui.MUTED), Ui.fill(app, 16));
    }

    @Override
    void shown() {
        if (!started) start();
    }

    void release() {
        if (scanner != null) scanner.cancel();
    }

    private void start() {
        NetInfo net = NetInfo.read(app);
        if (!net.connected || net.ip == null) {
            hint.setText("Connect to Wi-Fi, then scan");
            bar.setProgress(0);
            return;
        }
        release();
        started = true;
        rows.clear();
        list.removeAllViews();
        count.setText("0");
        hint.setText("Scanning " + net.ip.substring(0, net.ip.lastIndexOf('.')) + ".x");
        scan.setText("Scanning…");
        scan.setEnabled(false);
        final LanScanner s = scanner = new LanScanner(app, this);
        new Thread(() -> s.run(net)).start();
    }

    @Override
    public void progress(int done, int total) {
        post(() -> bar.setProgress(done, true));
    }

    @Override
    public void changed(List<LanScanner.Device> devices) {
        // Copy what is shown while the scanner still holds its lock.
        final List<String[]> data = new ArrayList<>();
        final List<Integer> icons = new ArrayList<>();
        for (LanScanner.Device d : devices) {
            StringBuilder more = new StringBuilder("IP address  " + d.ip);
            if (d.maker != null) more.append("\nMade by  ").append(d.maker);
            if (d.model != null) more.append("\nModel  ").append(d.model);
            if (!d.ports.isEmpty()) more.append("\nOpen ports  ").append(d.ports.toString().replaceAll("[\\[\\]]", ""));
            if (!d.services.isEmpty()) more.append("\nServices  ").append(String.join(", ", d.services).replace("_", ""));
            String title = d.name != null ? d.name : d.kind();
            data.add(new String[]{d.ip, title, d.kind() + " · " + d.ip, more.toString()});
            icons.add(d.icon());
        }
        post(() -> render(data, icons));
    }

    private void render(List<String[]> data, List<Integer> icons) {
        count.setText(String.valueOf(data.size()));
        for (int i = 0; i < data.size(); i++) {
            String[] d = data.get(i);
            View row = rows.get(d[0]);
            boolean fresh = row == null;
            if (fresh) {
                row = newRow(d[0]);
                rows.put(d[0], row);
                list.addView(row, Math.min(i, list.getChildCount()), Ui.fill(app, 8));
            }
            LinearLayout box = (LinearLayout) row;
            LinearLayout head = (LinearLayout) box.getChildAt(0);
            ((android.widget.ImageView) head.getChildAt(0)).setImageResource(icons.get(i));
            LinearLayout words = (LinearLayout) head.getChildAt(1);
            ((TextView) words.getChildAt(0)).setText(d[1]);
            ((TextView) words.getChildAt(1)).setText(d[2]);
            ((TextView) box.getChildAt(1)).setText(d[3]);
            if (fresh) Ui.enter(row, 0);
        }
    }

    private View newRow(String ip) {
        LinearLayout box = Ui.card(app);
        int p = Ui.dp(app, 16);
        box.setPadding(p, p, p, p);
        LinearLayout head = Ui.row(app);
        head.addView(Ui.icon(app, R.drawable.ic_chip, Ui.ACCENT), new LinearLayout.LayoutParams(Ui.dp(app, 24), Ui.dp(app, 24)));
        LinearLayout words = Ui.column(app);
        words.addView(Ui.strong(app, "", 15, Ui.TEXT));
        words.addView(Ui.text(app, "", 13, Ui.SECOND), Ui.fill(app, 4));
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(0, -2, 1);
        wp.leftMargin = Ui.dp(app, 16);
        head.addView(words, wp);
        box.addView(head);
        TextView more = Ui.text(app, "", 13, Ui.SECOND);
        more.setVisibility(open.contains(ip) ? VISIBLE : GONE);
        box.addView(more, Ui.fill(app, 12));
        Ui.pressable(box);
        box.setOnClickListener(v -> {
            boolean show = more.getVisibility() != VISIBLE;
            more.setVisibility(show ? VISIBLE : GONE);
            if (show) {
                open.add(ip);
                Ui.enter(more, 0);
            } else {
                open.remove(ip);
            }
        });
        return box;
    }

    @Override
    public void finished() {
        post(() -> {
            bar.setProgress(254, true);
            hint.setText("devices found · tap one for details");
            scan.setText("Scan again");
            scan.setEnabled(true);
        });
    }
}
