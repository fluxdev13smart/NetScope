package com.netscope.app;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One ICMP echo through the system ping tool. */
final class Ping {
    boolean reached;
    float ms = -1;
    int ttl;
    /** The address that answered, which differs from the target during a traceroute. */
    String from;

    static Ping once(String host, int hops) {
        Ping r = new Ping();
        // A leading dash would be read as an option.
        if (host.startsWith("-")) return r;
        Process p = null;
        try {
            p = new ProcessBuilder("/system/bin/ping", "-n", "-c", "1", "-W", "1", "-t", String.valueOf(hops), host)
                .redirectErrorStream(true).start();
            if (!p.waitFor(2000, TimeUnit.MILLISECONDS)) return r;
            try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = in.readLine()) != null) {
                    Matcher from = Pattern.compile("(?i)^(?:\\d+ bytes )?from ([0-9a-f.:]+?):? ").matcher(line);
                    if (from.find()) r.from = from.group(1);
                    Matcher ttl = Pattern.compile("ttl=(\\d+)").matcher(line);
                    Matcher time = Pattern.compile("time=([0-9.]+)").matcher(line);
                    if (ttl.find()) {
                        r.reached = true;
                        r.ttl = Integer.parseInt(ttl.group(1));
                    }
                    if (time.find()) r.ms = Float.parseFloat(time.group(1));
                }
            }
        } catch (Exception ignored) {
            // Treated as no answer.
        } finally {
            if (p != null) p.destroy();
        }
        return r;
    }
}
