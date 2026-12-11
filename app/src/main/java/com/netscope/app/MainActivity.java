
package com.netscope.app;

import android.Manifest;
import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.net.DhcpInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.view.animation.RotateAnimation;
import android.widget.*;

import java.net.InetAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private final int bg = 0xFF090F18, panel = 0xFF121D2A, muted = 0xFF91A4B8;
    private final int green = 0xFF72E6B2, white = 0xFFF2F6FA;

    private LinearLayout root, content;
    private TextView status;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
        build();
        showDashboard();
    }

    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private void build() {
        root = new LinearLayout(this);
        root.setOrientation(1);
        root.setPadding(22, 24, 22, 16);
        root.setBackgroundColor(bg);
        setContentView(root);

        TextView brand = text("NETSCOPE", 13, green);
        brand.setLetterSpacing(.18f);
        root.addView(brand);

        TextView title = text("Your network,\nyour business.", 29, white);
        title.setTypeface(null, 1);
        title.setPadding(0, 12, 0, 18);
        root.addView(title);

        content = new LinearLayout(this);
        content.setOrientation(1);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView footer = text(
            "PRIVATE BY DESIGN  •  NO ACCOUNTS  •  NO ANALYTICS", 9, muted
        );
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, 16, 0, 4);
        root.addView(footer);
    }

    private void card(String heading, String value, String detail) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(1);
        box.setPadding(16, 14, 16, 14);
        box.setBackground(shape(panel, 22));

        TextView h = text(heading.toUpperCase(), 10, green);
        h.setLetterSpacing(.12f);

        TextView v = text(value, 20, white);
        v.setTypeface(null, 1);
        v.setPadding(0, 7, 0, 3);

        TextView d = text(detail, 12, muted);

        box.addView(h);
        box.addView(v);
        box.addView(d);

        LinearLayout.LayoutParams lp =
            new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = 12;
        content.addView(box, lp);

        Animation a = new AlphaAnimation(0f, 1f);
        a.setDuration(380);
        box.startAnimation(a);
    }

    private void showDashboard() {
        content.removeAllViews();

        card("Connection",
            isWifiConnected() ? "Wi-Fi connected" : "No Wi-Fi connection",
            "Network details are read locally from Android.");

        card("Local IP address", getIp(),
            "Private address assigned to this phone.");

        card("Gateway / router", getGateway(),
            "Your local network gateway.");

        card("DNS server", getDns(),
            "Resolver reported by your Wi-Fi network.");

        card("Privacy", "On-device only",
            "No account, analytics SDK, or automatic cloud upload.");

        Button scan = new Button(this);
        scan.setText("DISCOVER LOCAL DEVICES");
        scan.setTextColor(bg);
        scan.setAllCaps(false);
        scan.setTextSize(14);
        scan.setBackground(shape(green, 18));
        scan.setOnClickListener(v -> discover());

        LinearLayout.LayoutParams p =
            new LinearLayout.LayoutParams(-1, 56);
        p.topMargin = 4;
        content.addView(scan, p);

        TextView note = text(
            "Device discovery checks your local subnet. Results depend on router isolation and Android network restrictions.",
            11, muted
        );
        note.setPadding(4, 12, 4, 0);
        content.addView(note);
    }

    private boolean isWifiConnected() {
        try {
            WifiManager w = (WifiManager)
                getApplicationContext().getSystemService(WIFI_SERVICE);
            return w != null && w.getConnectionInfo() != null
                && w.getConnectionInfo().getNetworkId() != -1;
        } catch (Exception e) {
            return false;
        }
    }

    private String getIp() {
        try {
            WifiManager w = (WifiManager)
                getApplicationContext().getSystemService(WIFI_SERVICE);
            WifiInfo i = w.getConnectionInfo();
            return Formatter.formatIpAddress(i.getIpAddress());
        } catch (Exception e) {
            return "Unavailable";
        }
    }

    private String getGateway() {
        try {
            WifiManager w = (WifiManager)
                getApplicationContext().getSystemService(WIFI_SERVICE);
            DhcpInfo d = w.getDhcpInfo();
            return d == null ? "Unavailable"
                : Formatter.formatIpAddress(d.gateway);
        } catch (Exception e) {
            return "Unavailable";
        }
    }

    private String getDns() {
        try {
            WifiManager w = (WifiManager)
                getApplicationContext().getSystemService(WIFI_SERVICE);
            DhcpInfo d = w.getDhcpInfo();
            return d == null ? "Unavailable"
                : Formatter.formatIpAddress(d.dns1);
        } catch (Exception e) {
            return "Unavailable";
        }
    }

    private void discover() {
        content.removeAllViews();

        TextView heading = text("Local device discovery", 22, white);
        heading.setTypeface(null, 1);
        content.addView(heading);

        status = text("Checking your local network…", 13, muted);
        status.setPadding(0, 8, 0, 16);
        content.addView(status);

        ProgressBar spinner = new ProgressBar(this);
        spinner.setIndeterminate(true);

        LinearLayout.LayoutParams sp =
            new LinearLayout.LayoutParams(54, 54);
        sp.gravity = Gravity.CENTER;
        content.addView(spinner, sp);

        TextView back = text("‹  Back to dashboard", 14, green);
        back.setPadding(0, 24, 0, 0);
        back.setOnClickListener(v -> showDashboard());
        content.addView(back);

        final String local = getIp();

        executor.execute(() -> {
            int found = 0;

            try {
                String[] parts = local.split("\\.");

                if (parts.length == 4 && !local.equals("0.0.0.0")) {
                    String base = parts[0] + "." + parts[1] + "." + parts[2] + ".";

                    for (int i = 1; i <= 254; i++) {
                        if (isFinishing()) break;

                        try {
                            InetAddress a =
                                InetAddress.getByName(base + i);
                            if (a.isReachable(250)) found++;
                        } catch (Exception ignored) {
                        }
                    }
                }
            } catch (Exception ignored) {
            }

            final int count = found;

            runOnUiThread(() -> {
                if (status != null) {
                    status.setText(
                        "Discovery finished. " + count +
                        " device(s) responded. Some devices block discovery, so this is not a complete inventory."
                    );
                }
            });
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
