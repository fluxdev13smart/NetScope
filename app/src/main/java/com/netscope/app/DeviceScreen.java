package com.netscope.app;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.widget.*;

import java.text.DateFormat;
import java.util.Date;

/** Full details for one device. */
final class DeviceScreen extends Screen {
    DeviceScreen(MainActivity app, Device d, Known known) {
        super(app, known.nickname(d) != null ? known.nickname(d) : d.label(), d.kind() + (d.isNew ? " · new on this network" : ""));
        addBack();

        ImageView picture = Art.view(app, d.kind());
        if (d.icon != null) picture.setImageBitmap(d.icon);
        LinearLayout stage = Ui.card(app);
        stage.setGravity(Gravity.CENTER);
        stage.addView(picture, new LinearLayout.LayoutParams(Ui.dp(app, 144), Ui.dp(app, 144)));
        stage.addView(Ui.text(app, d.icon != null ? "Picture published by the device" : "Illustration of this type of device", 12, Ui.MUTED));
        body.addView(stage, Ui.fill(app, 20));

        body.addView(Ui.heading(app, "Identity"), Ui.fill(app, 24));
        LinearLayout id = Ui.table(app);
        row(id, "Make", d.make());
        row(id, "Model", model(d.model));
        row(id, "Type", d.kind());
        row(id, "System", d.system());
        row(id, "Network name", d.name);
        row(id, "Host name", d.host);
        body.addView(id, Ui.fill(app, 12));

        body.addView(Ui.heading(app, "Network"), Ui.fill(app, 24));
        LinearLayout net = Ui.table(app);
        row(net, "IP address", d.ip);
        row(net, "MAC address", d.mac != null ? d.mac : "Hidden by Android");
        if (Oui.isPrivate(d.mac)) row(net, "MAC type", "Private (randomised)");
        row(net, "MAC maker", Oui.maker(app, d.mac));
        row(net, "Ping", d.pingMs >= 0 ? d.pingMs + " ms" : null);
        row(net, "First seen", d.firstSeen > 0 ? DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(d.firstSeen)) : "This scan");
        row(net, "Web page title", d.title);
        row(net, "Web server", d.server);
        body.addView(net, Ui.fill(app, 12));

        body.addView(Ui.heading(app, "Open ports and services"), Ui.fill(app, 24));
        LinearLayout open = Ui.table(app);
        for (int port : d.ports) row(open, Device.portName(port), String.valueOf(port));
        for (String s : d.services) row(open, "Announces", s.replace("_", ""));
        if (open.getChildCount() == 0) row(open, "Common ports", "None open");
        body.addView(open, Ui.fill(app, 12));

        TextView tools = Ui.button(app, "Ping, port scan and traceroute", true);
        tools.setOnClickListener(v -> app.open(new ToolsScreen(app, d.ip, d.mac)));
        body.addView(tools, Ui.fill(app, 24));
        if (d.ports.contains(80) || d.ports.contains(443)) {
            TextView web = Ui.button(app, "Open its web page", false);
            web.setOnClickListener(v -> {
                try {
                    app.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse((d.ports.contains(443) ? "https://" : "http://") + d.ip)));
                } catch (RuntimeException e) {
                    web.setText("No browser available");
                }
            });
            body.addView(web, Ui.fill(app, 12));
        }
        TextView rename = Ui.button(app, "Rename", false);
        rename.setOnClickListener(v -> {
            EditText input = new EditText(app);
            input.setSingleLine(true);
            input.setText(known.nickname(d));
            input.setHint(d.label());
            new AlertDialog.Builder(app).setTitle("Name this device").setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    known.rename(d, input.getText().toString().trim());
                    app.back();
                }).show();
        });
        body.addView(rename, Ui.fill(app, 12));
        animateIn();
    }

    private static void row(LinearLayout table, String label, String value) {
        if (value != null && !value.isEmpty()) Ui.line(table, label).setText(value);
    }

    /** Apple devices announce codes such as MacBookPro18,1. */
    private static String model(String m) {
        if (m == null) return null;
        String[][] families = {{"MacBookPro", "MacBook Pro"}, {"MacBookAir", "MacBook Air"}, {"Macmini", "Mac mini"}, {"iMac", "iMac"},
            {"AppleTV", "Apple TV"}, {"AudioAccessory", "HomePod"}, {"iPhone", "iPhone"}, {"iPad", "iPad"}};
        for (String[] f : families) if (m.startsWith(f[0]) && m.contains(",")) return f[1] + " (" + m + ")";
        return m;
    }
}
