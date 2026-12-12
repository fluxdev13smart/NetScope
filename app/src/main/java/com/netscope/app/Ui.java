package com.netscope.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;

/** Shared colours, type and building blocks. All spacing is on a 4dp grid. */
final class Ui {
    static final int BG = 0xFF0C0E12, CARD = 0xFF171A21, RAISED = 0xFF212630;
    static final int TEXT = 0xFFF1F3F7, SECOND = 0xFFA3ACBA, MUTED = 0xFF6D7685;
    static final int ACCENT = 0xFF4C9DFF, UP = 0xFFB58CFF, GOOD = 0xFF4FD18B, WARN = 0xFFF2BE5C, BAD = 0xFFF0766B;
    static final int HAIR = 0x14FFFFFF;

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static TextView text(Context c, CharSequence s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setFontFeatureSettings("tnum");
        t.setIncludeFontPadding(false);
        t.setLineSpacing(dp(c, 3), 1f);
        return t;
    }

    static TextView strong(Context c, CharSequence s, float sp, int color) {
        TextView t = text(c, s, sp, color);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams fill(Context c, int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(c, topDp);
        return p;
    }

    static LinearLayout card(Context c) {
        LinearLayout l = column(c);
        l.setBackground(new Glass(c, 16));
        int p = dp(c, 20);
        l.setPadding(p, p, p, p);
        return l;
    }

    static ImageView icon(Context c, int res, int color) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setColorFilter(color);
        return v;
    }

    /** Label on the left, value on the right. Returns the value view. */
    static TextView line(LinearLayout parent, String label) {
        Context c = parent.getContext();
        if (parent.getChildCount() > 0) {
            View d = new View(c);
            d.setBackgroundColor(HAIR);
            parent.addView(d, new LinearLayout.LayoutParams(-1, 1));
        }
        LinearLayout r = row(c);
        r.setMinimumHeight(dp(c, 48));
        r.addView(text(c, label, 14, SECOND));
        TextView v = text(c, "–", 14, TEXT);
        v.setGravity(Gravity.END);
        v.setTextIsSelectable(true);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.leftMargin = dp(c, 16);
        r.addView(v, p);
        parent.addView(r);
        return v;
    }

    static TextView button(Context c, String label, boolean primary) {
        TextView b = strong(c, label, 15, primary ? BG : TEXT);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(c, 52));
        b.setPadding(dp(c, 20), 0, dp(c, 20), 0);
        Glass g = new Glass(c, 12);
        g.solid(primary ? ACCENT : RAISED);
        b.setBackground(g);
        pressable(b);
        return b;
    }

    /** Small springy press feedback. */
    static void pressable(View v) {
        v.setClickable(true);
        v.setFocusable(true);
        v.setOnTouchListener((view, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                view.animate().scaleX(.97f).scaleY(.97f).setDuration(90).start();
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                view.animate().scaleX(1).scaleY(1).setDuration(220).start();
            }
            return false;
        });
    }

    /** Fade and rise, used once when a screen or list item appears. */
    static void enter(View v, int index) {
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        v.setAlpha(0);
        v.setTranslationY(dp(v.getContext(), 16));
        v.animate().alpha(1).translationY(0).setStartDelay(Math.min(index, 8) * 45L)
            .setDuration(420).setInterpolator(new DecelerateInterpolator(2)).start();
    }

    /** Flat rounded surface with a hairline edge. */
    static final class Glass extends Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private final float radius;

        Glass(Context c, float radiusDp) {
            radius = dp(c, radiusDp);
            fill.setColor(CARD);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(Math.max(1, dp(c, 1) / 2));
            edge.setColor(HAIR);
        }

        void solid(int color) {
            fill.setColor(color);
        }

        @Override
        protected void onBoundsChange(Rect b) {
            box.set(b);
            box.inset(edge.getStrokeWidth() / 2, edge.getStrokeWidth() / 2);
        }

        @Override
        public void draw(Canvas canvas) {
            canvas.drawRoundRect(box, radius, radius, fill);
            canvas.drawRoundRect(box, radius, radius, edge);
        }

        @Override
        public void getOutline(Outline o) {
            o.setRoundRect(getBounds(), radius);
        }

        @Override
        public void setAlpha(int a) { }

        @Override
        public void setColorFilter(ColorFilter f) { }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** Rounded card with compact side padding for label and value rows. */
    static LinearLayout table(Context c) {
        LinearLayout l = card(c);
        int p = dp(c, 16);
        l.setPadding(p, dp(c, 4), p, dp(c, 4));
        return l;
    }

    static TextView heading(Context c, String s) {
        return strong(c, s, 17, TEXT);
    }

    static TextView chip(Context c, String label) {
        TextView b = button(c, label, false);
        b.setMinHeight(dp(c, 40));
        b.setTextSize(13);
        b.setPadding(dp(c, 12), 0, dp(c, 12), 0);
        return b;
    }
}
