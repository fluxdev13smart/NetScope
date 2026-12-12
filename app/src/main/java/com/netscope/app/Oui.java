package com.netscope.app;

import android.content.Context;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/** Offline lookup of the company that owns a MAC address prefix (IEEE registry). */
final class Oui {
    private static Map<String, String> makers;

    private static synchronized Map<String, String> load(Context c) {
        if (makers != null) return makers;
        makers = new HashMap<>(48000);
        try (BufferedReader in = new BufferedReader(new InputStreamReader(
            new GZIPInputStream(c.getAssets().open("oui.bin")), StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab == 6) makers.put(line.substring(0, 6), line.substring(7));
            }
        } catch (IOException ignored) {
            // Lookups just return nothing.
        }
        return makers;
    }

    /** True for randomised "private" addresses, which have no maker. */
    static boolean isPrivate(String mac) {
        return mac != null && mac.length() > 1 && (Character.digit(mac.charAt(1), 16) & 2) != 0;
    }

    static String maker(Context c, String mac) {
        if (mac == null || mac.length() < 8 || isPrivate(mac)) return null;
        return load(c).get(mac.replace(":", "").substring(0, 6).toUpperCase(Locale.ROOT));
    }
}
