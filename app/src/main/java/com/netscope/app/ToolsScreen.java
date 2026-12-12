package com.netscope.app;

import android.text.InputType;
import android.widget.*;

import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** Ping, port scan, traceroute, DNS lookup and Wake-on-LAN. */
final class ToolsScreen extends Screen {
    private final EditText host, mac;
    private final TextView output;
    private final GraphView graph;
    private volatile int run;

    ToolsScreen(MainActivity app, String address, String hardware) {
        super(app, "Network tools", "Ping, ports, route, DNS and wake");
        addBack();
        host = field("Host or IP address", address);
        body.addView(host, Ui.fill(app, 20));

        LinearLayout a = Ui.row(app), b = Ui.row(app);
        add(a, "Ping", this::ping);
        add(a, "Port scan", this::ports);
        add(b, "Traceroute", this::trace);
        add(b, "DNS lookup", this::dns);
        body.addView(a, Ui.fill(app, 12));
        body.addView(b, Ui.fill(app, 8));

        LinearLayout result = Ui.card(app);
        graph = new GraphView(app, "ms", 0, 10);
        graph.setVisibility(GONE);
        result.addView(graph);
        output = Ui.text(app, "Results appear here", 13, Ui.SECOND);
        output.setTextIsSelectable(true);
        result.addView(output, Ui.fill(app, 8));
        body.addView(result, Ui.fill(app, 12));

        body.addView(Ui.heading(app, "Wake-on-LAN"), Ui.fill(app, 24));
        mac = field("MAC address, AA:BB:CC:DD:EE:FF", hardware);
        body.addView(mac, Ui.fill(app, 12));
        TextView wake = Ui.button(app, "Wake device", false);
        wake.setOnClickListener(v -> wake());
        body.addView(wake, Ui.fill(app, 8));
    }

    private EditText field(String hint, String value) {
        EditText e = new EditText(app);
        e.setHint(hint);
        e.setText(value);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setTextSize(14);
        e.setTextColor(Ui.TEXT);
        e.setHintTextColor(Ui.MUTED);
        e.setBackground(new Ui.Glass(app, 12));
        e.setPadding(Ui.dp(app, 16), 0, Ui.dp(app, 16), 0);
        e.setMinHeight(Ui.dp(app, 48));
        return e;
    }

    private void add(LinearLayout row, String label, Runnable action) {
        TextView t = Ui.button(app, label, false);
        t.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        if (row.getChildCount() > 0) p.leftMargin = Ui.dp(app, 8);
        row.addView(t, p);
    }

    @Override
    void hidden() {
        run++;
    }

    private interface Job {
        void run(String target, int id) throws Exception;
    }

    private void start(Job job) {
        String target = host.getText().toString().trim();
        if (target.isEmpty() || target.startsWith("-")) {
            output.setText("Enter a host name or IP address");
            return;
        }
        final int id = ++run;
        graph.clear();
        graph.setVisibility(GONE);
        output.setText("Working…");
        new Thread(() -> {
            try {
                job.run(target, id);
            } catch (UnknownHostException e) {
                say(id, "Host not found");
            } catch (Exception e) {
                say(id, "That did not work");
            }
        }).start();
    }

    private void say(int id, CharSequence text) {
        post(() -> {
            if (id == run) output.setText(text);
        });
    }

    private void ping() {
        start((target, id) -> {
            InetAddress.getByName(target);
            graph.post(() -> graph.setVisibility(VISIBLE));
            int sent = 0, got = 0;
            float sum = 0, min = Float.MAX_VALUE, max = 0;
            StringBuilder log = new StringBuilder();
            while (sent < 20 && id == run) {
                Ping p = Ping.once(target, 64);
                sent++;
                if (p.reached) {
                    got++;
                    sum += p.ms;
                    min = Math.min(min, p.ms);
                    max = Math.max(max, p.ms);
                    float ms = p.ms;
                    post(() -> {
                        if (id == run) graph.add(ms);
                    });
                }
                log.insert(0, "\n" + sent + ".  " + (p.reached ? p.ms + " ms" : "no answer"));
                String head = "Received " + got + " of " + sent + (got > 0 ? String.format(Locale.US, "\nMin %.1f · average %.1f · max %.1f ms", min, sum / got, max) : "");
                say(id, head + "\n" + log);
                Thread.sleep(500);
            }
        });
    }

    private void ports() {
        start((target, id) -> {
            InetAddress at = InetAddress.getByName(target);
            int[] common = {21, 22, 23, 25, 53, 80, 110, 135, 139, 143, 443, 445, 515, 548, 554, 587, 631, 993, 995, 1080,
                1433, 1723, 1883, 1900, 2049, 3000, 3306, 3389, 4000, 5000, 5001, 5060, 5432, 5555, 5900, 6379, 7000, 7100,
                8000, 8008, 8009, 8080, 8081, 8443, 8888, 9000, 9090, 9100, 10000, 32400, 49152, 62078};
            ExecutorService pool = Executors.newFixedThreadPool(16);
            List<Future<Integer>> checks = new ArrayList<>();
            for (int port : common) {
                checks.add(pool.submit(() -> {
                    try (Socket s = new Socket()) {
                        s.connect(new InetSocketAddress(at, port), 600);
                        return port;
                    } catch (java.io.IOException e) {
                        return 0;
                    }
                }));
            }
            StringBuilder open = new StringBuilder();
            for (Future<Integer> f : checks) {
                int port = f.get();
                if (port > 0) open.append('\n').append(port).append("   ").append(Device.portName(port));
            }
            pool.shutdown();
            say(id, "Checked " + common.length + " common ports\n" + (open.length() == 0 ? "\nNone open" : open));
        });
    }

    private void trace() {
        start((target, id) -> {
            String goal = InetAddress.getByName(target).getHostAddress();
            StringBuilder log = new StringBuilder("Route to " + goal + "\n");
            for (int hop = 1; hop <= 30 && id == run; hop++) {
                Ping p = Ping.once(goal, hop);
                log.append('\n').append(hop).append(".  ").append(p.from == null ? "no answer" : p.from);
                if (p.reached) log.append("   ").append(p.ms).append(" ms");
                say(id, log.toString());
                if (p.reached) break;
            }
        });
    }

    private void dns() {
        start((target, id) -> {
            StringBuilder out = new StringBuilder();
            for (InetAddress a : InetAddress.getAllByName(target)) {
                out.append(a.getHostAddress()).append('\n');
                String name = a.getCanonicalHostName();
                if (!name.equals(a.getHostAddress())) out.append("   ").append(name).append('\n');
            }
            say(id, out);
        });
    }

    private void wake() {
        String clean = mac.getText().toString().replaceAll("[:\\-\\s]", "");
        NetInfo net = NetInfo.read(app);
        if (!clean.matches("[0-9A-Fa-f]{12}") || net.ip == null) {
            output.setText(net.ip == null ? "Connect to Wi-Fi first" : "Enter a 12 digit MAC address");
            return;
        }
        final int id = ++run;
        new Thread(() -> {
            try (DatagramSocket socket = new DatagramSocket()) {
                byte[] packet = new byte[102];
                for (int i = 0; i < 6; i++) packet[i] = (byte) 0xFF;
                for (int i = 6; i < packet.length; i++) {
                    int at = (i % 6) * 2;
                    packet[i] = (byte) Integer.parseInt(clean.substring(at, at + 2), 16);
                }
                socket.setBroadcast(true);
                String all = net.ip.substring(0, net.ip.lastIndexOf('.') + 1) + "255";
                socket.send(new DatagramPacket(packet, packet.length, InetAddress.getByName(all), 9));
                say(id, "Wake signal sent. The device must have Wake-on-LAN turned on.");
            } catch (Exception e) {
                say(id, "Could not send the wake signal");
            }
        }).start();
    }
}
