package com.netscope.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.ArrayList;
import java.util.List;

/** One hump per network, placed by frequency and height by signal. */
final class ChannelView extends View {
    static final class Hump {
        final int center, width, rssi;
        final String name;
        final boolean mine;

        Hump(int center, int width, int rssi, String name, boolean mine) {
            this.center = center;
            this.width = width;
            this.rssi = rssi;
            this.name = name;
            this.mine = mine;
        }
    }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private List<Hump> humps = new ArrayList<>();
    private int low = 2400, high = 2490;
    private int[] ticks = {1, 6, 11};
    private float grow = 1;

    ChannelView(Context c) {
        super(c);
    }

    void set(int band, List<Hump> list) {
        humps = list;
        if (band == 0) {
            low = 2397; high = 2487; ticks = new int[]{1, 6, 11};
        } else if (band == 1) {
            low = 5150; high = 5895; ticks = new int[]{36, 52, 100, 132, 165};
        } else {
            low = 5925; high = 7125; ticks = new int[]{1, 49, 97, 145, 193};
        }
        ValueAnimator a = ValueAnimator.ofFloat(0, 1);
        a.setDuration(600);
        a.setInterpolator(new DecelerateInterpolator(2));
        a.addUpdateListener(v -> {
            grow = (float) v.getAnimatedValue();
            invalidate();
        });
        a.start();
        setContentDescription("Channel graph, networks shown: " + list.size());
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Ui.dp(getContext(), 192));
    }

    private float x(float f) {
        return (f - low) / (high - low) * getWidth();
    }

    @Override
    protected void onDraw(Canvas c) {
        float base = getHeight() - Ui.dp(getContext(), 20);
        float top = Ui.dp(getContext(), 20);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Ui.HAIR);
        for (int i = 0; i < 4; i++) c.drawRect(0, top + (base - top) * i / 3, getWidth(), top + (base - top) * i / 3 + 1, p);
        p.setTextSize(Ui.dp(getContext(), 11));
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(Ui.MUTED);
        for (int t : ticks) {
            int f = low < 3000 ? 2407 + t * 5 : low < 5900 ? 5000 + t * 5 : 5950 + t * 5;
            c.drawText(String.valueOf(t), x(f), getHeight() - Ui.dp(getContext(), 4), p);
        }
        for (Hump h : humps) {
            float peak = base - (base - top) * Math.max(.06f, Math.min(1, (h.rssi + 100) / 70f)) * grow;
            float l = x(h.center - h.width / 2f), r = x(h.center + h.width / 2f), m = (l + r) / 2;
            path.rewind();
            path.moveTo(l, base);
            path.cubicTo(l + (m - l) * .45f, base, l + (m - l) * .4f, peak, m, peak);
            path.cubicTo(r - (r - m) * .4f, peak, r - (r - m) * .45f, base, r, base);
            int color = h.mine ? Ui.ACCENT : 0xFF8795A8;
            p.setStyle(Paint.Style.FILL);
            p.setColor(color);
            p.setAlpha(h.mine ? 56 : 24);
            c.drawPath(path, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Ui.dp(getContext(), h.mine ? 2 : 1));
            p.setAlpha(h.mine ? 255 : 150);
            c.drawPath(path, p);
            if (h.mine || h.rssi > -60) {
                p.setStyle(Paint.Style.FILL);
                p.setAlpha(255);
                p.setColor(h.mine ? Ui.ACCENT : Ui.SECOND);
                String n = h.name.length() > 14 ? h.name.substring(0, 13) + "…" : h.name;
                c.drawText(n, Math.max(p.measureText(n) / 2, Math.min(getWidth() - p.measureText(n) / 2, m)), peak - Ui.dp(getContext(), 6), p);
            }
        }
    }
}
