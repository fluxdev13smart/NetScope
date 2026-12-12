package com.netscope.app;

import android.content.res.ColorStateList;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.*;

import java.util.*;

final class DevicesScreen extends Screen implements LanScanner.Listener {
    private final TextView count, scan, hint;
    private final ProgressBar bar;
    private final LinearLayout list, filters;
    private final EditText search;
    private List<Device> devices = new ArrayList<>();
    private final Set<String> animated = new HashSet<>();
    private String filter = "All";
    private LanScanner scanner;
    private Known known;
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

        search = new EditText(app);
        search.setHint("Search name, IP or maker");
        search.setSingleLine(true);
        search.setTextSize(14);
        search.setTextColor(Ui.TEXT);
        search.setHintTextColor(Ui.MUTED);
        search.setBackground(new Ui.Glass(app, 12));
        search.setPadding(Ui.dp(app, 16), 0, Ui.dp(app, 16), 0);
        search.setMinHeight(Ui.dp(app, 48));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) {
                render();
            }
        });
        body.addView(search, Ui.fill(app, 12));

        HorizontalScrollView sideways = new HorizontalScrollView(app);
        sideways.setHorizontalScrollBarEnabled(false);
        filters = Ui.row(app);
        sideways.addView(filters);
        body.addView(sideways, Ui.fill(app, 12));

        list = Ui.column(app);
        body.addView(list, Ui.fill(app, 4));
        body.addView(Ui.text(app, "Sleeping devices can be missed. Android hides most MAC addresses from apps, so they show only when a device shares its own.", 12, Ui.MUTED), Ui.fill(app, 16));
    }

    @Override
    void shown() {
        if (!started) start();
        else render();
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
        known = new Known(app, net);
        devices = new ArrayList<>();
        animated.clear();
        render();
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
    public void changed(List<Device> found) {
        post(() -> {
            devices = found;
            known.apply(devices);
            render();
        });
    }

    private void render() {
        count.setText(String.valueOf(devices.size()));
        Map<String, Integer> kinds = new TreeMap<>();
        int fresh = 0;
        for (Device d : devices) {
            kinds.merge(d.kind(), 1, Integer::sum);
            if (d.isNew) fresh++;
        }
        filters.removeAllViews();
        chip("All", devices.size());
        if (fresh > 0) chip("New", fresh);
        for (Map.Entry<String, Integer> e : kinds.entrySet()) chip(e.getKey(), e.getValue());

        String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        list.removeAllViews();
        for (Device d : devices) {
            String nick = known == null ? null : known.nickname(d);
            String title = nick != null ? nick : d.label();
            if (!filter.equals("All") && !(filter.equals("New") ? d.isNew : d.kind().equals(filter))) continue;
            if (!q.isEmpty() && !(title + " " + d.ip + " " + d.make() + " " + d.model + " " + d.mac).toLowerCase(Locale.ROOT).contains(q)) continue;
            View row = row(d, title);
            list.addView(row, Ui.fill(app, 8));
            if (animated.add(d.ip)) Ui.enter(row, 0);
        }
    }

    private void chip(String name, int n) {
        TextView c = Ui.chip(app, name + "  " + n);
        c.setTextColor(name.equals(filter) ? Ui.ACCENT : Ui.SECOND);
        c.setOnClickListener(v -> {
            filter = name;
            render();
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.rightMargin = Ui.dp(app, 8);
        filters.addView(c, p);
    }

    private View row(Device d, String title) {
        LinearLayout box = Ui.row(app);
        box.setBackground(new Ui.Glass(app, 16));
        int p = Ui.dp(app, 12);
        box.setPadding(p, p, p, p);
        ImageView picture = Art.view(app, d.kind());
        if (d.icon != null) picture.setImageBitmap(d.icon);
        box.addView(picture, new LinearLayout.LayoutParams(Ui.dp(app, 56), Ui.dp(app, 56)));
        LinearLayout words = Ui.column(app);
        words.addView(Ui.strong(app, d.self ? title + "  (this phone)" : title, 15, Ui.TEXT));
        List<String> facts = new ArrayList<>();
        if (d.make() != null) facts.add(d.make());
        if (d.model != null) facts.add(d.model);
        if (!title.equals(d.kind())) facts.add(d.kind());
        words.addView(Ui.text(app, facts.isEmpty() ? "Maker unknown" : String.join(" · ", facts), 13, Ui.SECOND), Ui.fill(app, 4));
        words.addView(Ui.text(app, d.ip + (d.mac != null ? " · " + d.mac : ""), 12, Ui.MUTED), Ui.fill(app, 4));
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(0, -2, 1);
        wp.leftMargin = Ui.dp(app, 12);
        box.addView(words, wp);
        if (d.isNew) box.addView(Ui.strong(app, "New", 12, Ui.WARN));
        else if (d.pingMs >= 0 && !d.self) box.addView(Ui.text(app, Math.round(d.pingMs) + " ms", 12, d.pingMs < 50 ? Ui.GOOD : Ui.WARN));
        Ui.pressable(box);
        box.setOnClickListener(v -> app.open(new DeviceScreen(app, d, known)));
        return box;
    }

    @Override
    public void finished() {
        post(() -> {
            bar.setProgress(254, true);
            hint.setText("devices found · tap one for details");
            scan.setText("Scan again");
            scan.setEnabled(true);
            known.apply(devices);
            render();
            known.remember(devices);
        });
    }
}
