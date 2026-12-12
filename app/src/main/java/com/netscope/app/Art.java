package com.netscope.app;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;

import java.util.Locale;

/** Original illustrations of device types, drawn in a 96 by 96 space. */
final class Art extends Drawable {
    private final String kind;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    Art(String kind) {
        this.kind = kind.toLowerCase(Locale.ROOT);
    }

    static ImageView view(Context c, String kind) {
        ImageView v = new ImageView(c);
        v.setImageDrawable(new Art(kind));
        v.setContentDescription(kind);
        return v;
    }

    private void box(Canvas c, float x, float y, float w, float h, float round, int top, int bottom) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(x, y, x + w * .35f, y + h, top, bottom, Shader.TileMode.CLAMP));
        r.set(x, y, x + w, y + h);
        c.drawRoundRect(r, round, round, p);
        p.setShader(null);
    }

    private void body(Canvas c, float x, float y, float w, float h, float round) {
        box(c, x, y, w, h, round, 0xFFE9EDF4, 0xFF8B95A6);
    }

    private void dark(Canvas c, float x, float y, float w, float h, float round) {
        box(c, x, y, w, h, round, 0xFF465066, 0xFF1B202B);
    }

    private void screen(Canvas c, float x, float y, float w, float h, float round) {
        box(c, x, y, w, h, round, 0xFF5AA8FF, 0xFF1C2F63);
        p.setColor(0x24FFFFFF);
        Path shine = new Path();
        shine.moveTo(x + w * .45f, y);
        shine.lineTo(x + w - round, y);
        shine.lineTo(x + w * .3f, y + h);
        shine.lineTo(x + w * .1f, y + h);
        shine.close();
        c.drawPath(shine, p);
    }

    private void dot(Canvas c, float x, float y, float radius, int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawCircle(x, y, radius, p);
    }

    private void line(Canvas c, float x1, float y1, float x2, float y2, float width, int color) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(width);
        p.setColor(color);
        c.drawLine(x1, y1, x2, y2, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void arc(Canvas c, float cx, float cy, float radius, float start, float sweep, float width, int color) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(width);
        p.setColor(color);
        r.set(cx - radius, cy - radius, cx + radius, cy + radius);
        c.drawArc(r, start, sweep, false, p);
        p.setStyle(Paint.Style.FILL);
    }

    private boolean is(String... words) {
        for (String w : words) if (kind.contains(w)) return true;
        return false;
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        float s = Math.min(b.width(), b.height()) / 96f;
        c.save();
        c.translate(b.left + (b.width() - 96 * s) / 2, b.top + (b.height() - 96 * s) / 2);
        c.scale(s, s);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x38000000);
        r.set(16, 84, 80, 90);
        c.drawOval(r, p);

        if (is("router", "network")) {
            line(c, 24, 56, 16, 18, 5, 0xFF8B95A6);
            line(c, 72, 56, 80, 18, 5, 0xFF8B95A6);
            body(c, 10, 52, 76, 28, 10);
            for (int i = 0; i < 4; i++) dot(c, 24 + i * 9, 68, 2.4f, i == 0 ? 0xFF4FD18B : 0xFF2C6FD6);
            arc(c, 48, 40, 10, 225, 90, 4, 0xFF4C9DFF);
            arc(c, 48, 40, 20, 225, 90, 4, 0xFF4C9DFF);
        } else if (is("tablet", "ipad")) {
            dark(c, 16, 10, 64, 76, 9);
            screen(c, 20, 15, 56, 66, 5);
        } else if (is("phone", "iphone")) {
            dark(c, 27, 6, 42, 82, 11);
            screen(c, 30, 9, 36, 76, 8);
            box(c, 40, 12, 16, 5, 2.5f, 0xFF10141C, 0xFF10141C);
        } else if (is("tv", "streamer")) {
            dark(c, 4, 16, 88, 54, 6);
            screen(c, 8, 20, 80, 46, 3);
            line(c, 34, 82, 62, 82, 5, 0xFF8B95A6);
            line(c, 48, 71, 48, 80, 7, 0xFF8B95A6);
        } else if (is("laptop", "macbook", "computer")) {
            dark(c, 16, 20, 64, 46, 6);
            screen(c, 20, 24, 56, 38, 3);
            body(c, 6, 66, 84, 12, 6);
            box(c, 38, 66, 20, 4, 2, 0xFF6D7788, 0xFF6D7788);
        } else if (is("desktop", "server", "nas")) {
            body(c, 24, 8, 48, 78, 9);
            for (int i = 0; i < 3; i++) box(c, 32, 18 + i * 14, 32, 8, 4, 0xFF39435A, 0xFF1B202B);
            dot(c, 48, 70, 5, 0xFF4C9DFF);
        } else if (is("headphone", "audio", "earbud")) {
            arc(c, 48, 50, 30, 180, 180, 8, 0xFFAEB7C6);
            dark(c, 10, 46, 20, 34, 10);
            dark(c, 66, 46, 20, 34, 10);
        } else if (is("speaker")) {
            body(c, 24, 8, 48, 78, 22);
            dot(c, 48, 60, 16, 0xFF232A38);
            dot(c, 48, 60, 7, 0xFF4C9DFF);
            dot(c, 48, 28, 7, 0xFF232A38);
        } else if (is("printer")) {
            body(c, 28, 8, 40, 30, 4);
            dark(c, 10, 32, 76, 38, 10);
            body(c, 24, 58, 48, 28, 3);
            line(c, 32, 68, 64, 68, 3, 0xFF8B95A6);
            line(c, 32, 76, 54, 76, 3, 0xFF8B95A6);
            dot(c, 74, 44, 3, 0xFF4FD18B);
        } else if (is("camera")) {
            body(c, 14, 20, 68, 56, 20);
            dot(c, 48, 48, 22, 0xFF232A38);
            dot(c, 48, 48, 13, 0xFF2C6FD6);
            dot(c, 43, 43, 4, 0x99FFFFFF);
        } else if (is("console", "game", "playstation", "xbox", "nintendo")) {
            body(c, 6, 28, 84, 46, 22);
            line(c, 22, 50, 38, 50, 6, 0xFF232A38);
            line(c, 30, 42, 30, 58, 6, 0xFF232A38);
            dot(c, 66, 44, 5, 0xFF4C9DFF);
            dot(c, 74, 54, 5, 0xFFF0766B);
        } else if (is("watch", "wearable", "band")) {
            dark(c, 34, 4, 28, 88, 8);
            body(c, 24, 24, 48, 48, 16);
            screen(c, 29, 29, 38, 38, 11);
        } else if (is("keyboard", "mouse")) {
            body(c, 30, 14, 36, 68, 18);
            line(c, 48, 22, 48, 36, 5, 0xFF2C6FD6);
        } else if (is("light", "plug", "smart", "sensor", "iot")) {
            body(c, 20, 18, 56, 60, 16);
            dot(c, 39, 46, 5, 0xFF232A38);
            dot(c, 57, 46, 5, 0xFF232A38);
            dot(c, 48, 66, 3.5f, 0xFF4FD18B);
        } else if (is("tag", "tracker", "beacon")) {
            body(c, 18, 18, 60, 60, 30);
            dot(c, 48, 48, 17, 0xFF232A38);
            dot(c, 48, 48, 6, 0xFF4C9DFF);
        } else {
            dark(c, 18, 18, 60, 60, 16);
            arc(c, 48, 44, 10, 180, 270, 5, 0xFFE9EDF4);
            line(c, 48, 54, 48, 57, 5, 0xFFE9EDF4);
            dot(c, 48, 68, 3.2f, 0xFFE9EDF4);
        }
        c.restore();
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
