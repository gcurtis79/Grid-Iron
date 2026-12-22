// SPDX-License-Identifier: GPL-3.0-or-later
package com.gcurtis79.gridiron;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

/** Colours and drawing shared by every screen. */
final class Neon {
    static final int BG = 0xFF02070D, PANEL = 0xE6051420, CYAN = 0xFF00E5FF, DIM = 0xFF6FA9B8,
            WHITE = 0xFFE8FCFF, ORANGE = 0xFFFF8A1F, RED = 0xFFFF4D4D;
    static final Typeface MONO = Typeface.create("monospace", Typeface.NORMAL);
    static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    static float dp(Context c, float v) { return v * c.getResources().getDisplayMetrics().density; }

    static int alpha(int color, int alpha) { return (color & 0xFFFFFF) | alpha << 24; }

    static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int out = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int x = a >> shift & 0xFF, y = b >> shift & 0xFF;
            out = out << 8 | Math.round(x + (y - x) * t);
        }
        return out;
    }

    /** Draws a line with a soft glow around it. */
    static void glow(Canvas c, Path path, Paint p, int color, float width) {
        p.setStyle(Paint.Style.STROKE);
        p.setColor(alpha(color, 28));
        p.setStrokeWidth(width * 5);
        c.drawPath(path, p);
        p.setColor(alpha(color, 60));
        p.setStrokeWidth(width * 2.6f);
        c.drawPath(path, p);
        p.setColor(color);
        p.setStrokeWidth(width);
        c.drawPath(path, p);
    }

    static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(MEDIUM);
        return t;
    }

    /** A button face with a small name above its main text. */
    static CharSequence named(String name, String main) {
        if (name.isEmpty()) return main;
        SpannableString s = new SpannableString(name + "\n" + main);
        s.setSpan(new RelativeSizeSpan(.75f), 0, name.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }

    static TextView heading(Context c, String s) {
        TextView t = text(c, s, 13, CYAN);
        t.setLetterSpacing(.2f);
        return t;
    }

    static TextView button(Context c, String s, int color, View.OnClickListener click) {
        TextView t = text(c, s, 16, color);
        t.setGravity(Gravity.CENTER);
        t.setLetterSpacing(.06f);
        t.setMinHeight((int) dp(c, 50));
        t.setBackground(new Panel(c, color));
        t.setOnClickListener(click);
        t.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View v,
                    android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(v, info);
                info.setClassName("android.widget.Button");
            }
        });
        return t;
    }

    static void recolor(TextView button, int color) {
        button.setTextColor(color);
        ((Panel) button.getBackground()).setColor(color);
    }

    /** A dark panel with two cut corners and a glowing edge. */
    static final class Panel extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final float cut, line;
        private int color;

        Panel(Context c, int color) {
            this.color = color;
            cut = dp(c, 10);
            line = dp(c, 1.2f);
        }

        void setColor(int color) { this.color = color; invalidateSelf(); }

        @Override public void draw(Canvas c) {
            float in = line * 2.5f, l = in, t = in, r = getBounds().width() - in, b = getBounds().height() - in;
            path.rewind();
            path.moveTo(l + cut, t);
            path.lineTo(r, t);
            path.lineTo(r, b - cut);
            path.lineTo(r - cut, b);
            path.lineTo(l, b);
            path.lineTo(l, t + cut);
            path.close();
            boolean pressed = false;
            for (int s : getState()) pressed |= s == android.R.attr.state_pressed;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(pressed ? mix(PANEL, color, .35f) : PANEL);
            c.drawPath(path, paint);
            glow(c, path, paint, color, line);
        }

        @Override public boolean isStateful() { return true; }
        @Override protected boolean onStateChange(int[] state) { invalidateSelf(); return true; }
        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** The grid floor running to the horizon, behind everything. */
    static final class Floor extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float line;

        Floor(Context c) { line = dp(c, 1); }

        @Override public void draw(Canvas c) {
            float w = getBounds().width(), h = getBounds().height(), horizon = h * .62f;
            c.drawColor(BG);
            paint.setStrokeWidth(line);
            paint.setShader(new LinearGradient(0, horizon, 0, h, alpha(CYAN, 0), alpha(CYAN, 80), Shader.TileMode.CLAMP));
            for (int i = -14; i <= 14; i++) {
                c.drawLine(w / 2 + i * w * .035f, horizon, w / 2 + i * w * .22f, h, paint);
            }
            for (int i = 1; i <= 12; i++) {
                float t = i / 12f, y = horizon + (h - horizon) * t * t;
                c.drawLine(0, y, w, y, paint);
            }
            paint.setShader(null);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    private Neon() {}
}
