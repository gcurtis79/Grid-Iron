// SPDX-License-Identifier: GPL-3.0-or-later
package com.gcurtis79.gridiron;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** The ring that shows tip temperature against the target. */
final class GaugeView extends View {
    private static final int SEGMENTS = 54;
    private static final float START = 135, SWEEP = 270;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF oval = new RectF();
    private int tip, set, max = 450;
    private boolean heating, fahrenheit;
    private String mode = "", hint = "";
    private float shown;

    GaugeView(Context c) { super(c); }

    void show(int tip, int set, int max, boolean heating, boolean fahrenheit, String mode, String hint) {
        this.tip = tip;
        this.set = set;
        this.max = Math.max(1, max);
        this.heating = heating;
        this.fahrenheit = fahrenheit;
        this.mode = mode;
        this.hint = hint;
        setContentDescription("Tip " + tip + " degrees, target " + set + ", " + mode.toLowerCase() + ". " + hint);
        invalidate();
    }

    @Override protected void onMeasure(int w, int h) {
        int size = Math.min(MeasureSpec.getSize(w), (int) Neon.dp(getContext(), 300));
        setMeasuredDimension(size, (int) (size * .9f));
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), cx = w / 2, cy = w * .5f, r = w * .42f;
        shown += (tip - shown) * .2f;
        if (Math.abs(tip - shown) > .5f) postInvalidateOnAnimation();
        else shown = tip;

        // Segments
        oval.set(cx - r, cy - r, cx + r, cy + r);
        float step = SWEEP / SEGMENTS;
        for (int i = 0; i < SEGMENTS; i++) {
            float at = (i + .5f) / SEGMENTS;
            boolean lit = at <= shown / max;
            int color = Neon.mix(Neon.CYAN, Neon.ORANGE, (at - .3f) * 1.8f);
            path.rewind();
            path.addArc(oval, START + i * step, step * .62f);
            if (lit) {
                Neon.glow(c, path, paint, color, w * .022f);
            } else {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(w * .022f);
                paint.setColor(Neon.alpha(Neon.CYAN, 36));
                c.drawPath(path, paint);
            }
        }
        // Thin inner ring
        float in = r * .85f;
        oval.set(cx - in, cy - in, cx + in, cy + in);
        path.rewind();
        path.addArc(oval, START, SWEEP);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(w * .004f);
        paint.setColor(Neon.alpha(Neon.CYAN, 130));
        c.drawPath(path, paint);

        // Target marker
        double a = Math.toRadians(START + SWEEP * Math.min(1f, set / (float) max));
        path.rewind();
        path.moveTo(cx + (float) Math.cos(a) * r * .88f, cy + (float) Math.sin(a) * r * .88f);
        path.lineTo(cx + (float) Math.cos(a) * r * 1.1f, cy + (float) Math.sin(a) * r * 1.1f);
        Neon.glow(c, path, paint, Neon.WHITE, w * .008f);

        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Neon.MEDIUM);
        int hot = heating ? Neon.ORANGE : Neon.CYAN;
        paint.setLetterSpacing(.15f);
        paint.setColor(hot);
        paint.setTextSize(w * .045f);
        c.drawText(mode, cx, cy - w * .17f, paint);
        paint.setLetterSpacing(0);
        paint.setColor(Neon.WHITE);
        paint.setShadowLayer(w * .04f, 0, 0, hot);
        paint.setTextSize(w * .24f);
        c.drawText(String.valueOf(tip), cx, cy + w * .08f, paint);
        paint.clearShadowLayer();
        paint.setColor(Neon.DIM);
        paint.setTextSize(w * .06f);
        c.drawText(fahrenheit ? "°F tip" : "°C tip", cx, cy + w * .17f, paint);
        paint.setColor(Neon.WHITE);
        paint.setTextSize(w * .048f);
        c.drawText(hint, cx, cy + w * .35f, paint);
    }
}
