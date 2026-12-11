package com.netscope.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Rings are distance. The angle only spreads devices apart and is not a direction. */
final class RadarView extends View {
    static final class Blip {
        final int angle;
        final float distance;

        Blip(String id, float metres) {
            angle = Math.abs(id.hashCode() % 360);
            distance = metres;
        }
    }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix turn = new Matrix();
    private Shader sweep;
    private List<Blip> blips = new ArrayList<>();
    private boolean running;

    RadarView(Context c) {
        super(c);
    }

    void set(List<Blip> list) {
        blips = list;
        setContentDescription(list.size() + " Bluetooth devices nearby");
        invalidate();
    }

    void running(boolean r) {
        running = r && ValueAnimator.areAnimatorsEnabled();
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        setMeasuredDimension(width, width);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        sweep = new SweepGradient(w / 2f, h / 2f,
            new int[]{0x0072E6B2, 0x0072E6B2, 0x5972E6B2}, new float[]{0, .7f, 1});
    }

    @Override
    protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f, r = cx - Ui.dp(getContext(), 4);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Ui.dp(getContext(), 1));
        p.setColor(0x2672E6B2);
        for (int i = 1; i <= 3; i++) c.drawCircle(cx, cy, r * i / 3, p);
        c.drawLine(cx - r, cy, cx + r, cy, p);
        c.drawLine(cx, cy - r, cx, cy + r, p);

        float angle = (System.currentTimeMillis() % 3200) / 3200f * 360;
        p.setStyle(Paint.Style.FILL);
        if (running) {
            turn.setRotate(angle, cx, cy);
            sweep.setLocalMatrix(turn);
            p.setShader(sweep);
            c.drawCircle(cx, cy, r, p);
            p.setShader(null);
        }

        p.setColor(Ui.MUTED);
        p.setTextSize(Ui.dp(getContext(), 11));
        p.setTextAlign(Paint.Align.LEFT);
        String[] labels = {"1 m", "4 m", "10 m+"};
        for (int i = 1; i <= 3; i++) c.drawText(labels[i - 1], cx + Ui.dp(getContext(), 4), cy - r * i / 3 + Ui.dp(getContext(), 14), p);

        for (Blip b : blips) {
            float d = b.distance;
            float k = d <= 1 ? d / 3 : d <= 4 ? 1 / 3f + (d - 1) / 9 : Math.min(.96f, 2 / 3f + (d - 4) / 18);
            double a = Math.toRadians(b.angle);
            float x = cx + (float) Math.cos(a) * r * Math.max(.08f, k), y = cy + (float) Math.sin(a) * r * Math.max(.08f, k);
            float since = (angle - b.angle + 360) % 360;
            float glow = running ? Math.max(0, 1 - since / 140) : 0;
            p.setColor(Ui.ACCENT);
            p.setAlpha((int) (60 * glow));
            c.drawCircle(x, y, Ui.dp(getContext(), 6 + 8 * glow), p);
            p.setAlpha(255);
            c.drawCircle(x, y, Ui.dp(getContext(), 4), p);
        }
        p.setColor(Ui.TEXT);
        c.drawCircle(cx, cy, Ui.dp(getContext(), 5), p);
        if (running) postInvalidateOnAnimation();
    }
}
