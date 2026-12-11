package com.netscope.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Arc dial with signal rings. Used for Wi-Fi strength and the speed gauge. */
final class DialView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arc = new RectF();
    private float level;
    private String big = "–", unit = "", caption = "";
    private int color = Ui.ACCENT;
    private boolean busy;
    private ValueAnimator anim;

    DialView(Context c) {
        super(c);
    }

    void set(float target, String big, String unit, String caption, int color) {
        this.big = big;
        this.unit = unit;
        this.caption = caption;
        this.color = color;
        setContentDescription(big + " " + unit + ", " + caption);
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(level, Math.max(0, Math.min(1, target)));
        anim.setDuration(700);
        anim.setInterpolator(new DecelerateInterpolator(2));
        anim.addUpdateListener(a -> {
            level = (float) a.getAnimatedValue();
            invalidate();
        });
        anim.start();
        invalidate();
    }

    /** While busy, rings ripple outwards. */
    void busy(boolean b) {
        busy = b && ValueAnimator.areAnimatorsEnabled();
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        setMeasuredDimension(width, Math.min(width, Ui.dp(getContext(), 272)));
    }

    @Override
    protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float r = Math.min(cx, cy) - Ui.dp(getContext(), 12);
        float stroke = Ui.dp(getContext(), 12);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Ui.dp(getContext(), 1));
        for (int i = 0; i < 3; i++) {
            float t = busy ? ((System.currentTimeMillis() % 1800) / 1800f + i / 3f) % 1 : (i + 1) / 4f;
            p.setColor(color);
            p.setAlpha(busy ? (int) (60 * (1 - t)) : 18);
            c.drawCircle(cx, cy, r * (.35f + .55f * t), p);
        }

        arc.set(cx - r, cy - r, cx + r, cy + r);
        p.setStrokeWidth(stroke);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(0x14FFFFFF);
        c.drawArc(arc, 135, 270, false, p);
        p.setColor(color);
        if (level > .002f) c.drawArc(arc, 135, 270 * level, false, p);
        if (level > .002f) {
            double a = Math.toRadians(135 + 270 * level);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Ui.TEXT);
            c.drawCircle(cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r, stroke * .28f, p);
        }

        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        p.setFontFeatureSettings("tnum");
        p.setColor(Ui.TEXT);
        p.setTextSize(Ui.dp(getContext(), 56));
        c.drawText(big, cx, cy + Ui.dp(getContext(), 12), p);
        p.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        p.setTextSize(Ui.dp(getContext(), 14));
        p.setColor(Ui.SECOND);
        c.drawText(unit, cx, cy + Ui.dp(getContext(), 40), p);
        p.setColor(color);
        c.drawText(caption, cx, cy + r * .86f, p);

        if (busy) postInvalidateOnAnimation();
    }
}
