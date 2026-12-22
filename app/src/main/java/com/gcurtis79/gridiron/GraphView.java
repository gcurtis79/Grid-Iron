// SPDX-License-Identifier: GPL-3.0-or-later
package com.gcurtis79.gridiron;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Tip temperature over the last two minutes, with the target as a dashed line. */
final class GraphView extends View {
    private static final int SIZE = 240; // Two readings a second.
    private final int[] tips = new int[SIZE], sets = new int[SIZE];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private int count, max = 450;

    GraphView(Context c) {
        super(c);
        setBackground(new Neon.Panel(c, 0xFF1B6E80));
        setContentDescription("Temperature over the last two minutes");
    }

    void add(int tip, int set, int max) {
        if (count == SIZE) {
            System.arraycopy(tips, 1, tips, 0, SIZE - 1);
            System.arraycopy(sets, 1, sets, 0, SIZE - 1);
            count--;
        }
        tips[count] = tip;
        sets[count++] = set;
        this.max = Math.max(1, max);
        invalidate();
    }

    void clear() { count = 0; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        float pad = Neon.dp(getContext(), 12), w = getWidth() - pad * 2, h = getHeight() - pad * 2;
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(Neon.MEDIUM);
        paint.setTextSize(Neon.dp(getContext(), 11));
        paint.setColor(Neon.DIM);
        c.drawText("LAST 2 MIN", pad, pad + paint.getTextSize() * .7f, paint);
        if (count < 2) return;
        c.save();
        c.translate(pad, pad);
        paint.setStrokeWidth(Neon.dp(getContext(), 1));
        paint.setColor(Neon.WHITE);
        for (int i = 1; i < count; i++) {
            if (i % 6 < 3) c.drawLine(x(i - 1, w), y(sets[i], h), x(i, w), y(sets[i], h), paint);
        }
        path.rewind();
        path.moveTo(x(0, w), y(tips[0], h));
        for (int i = 1; i < count; i++) path.lineTo(x(i, w), y(tips[i], h));
        Neon.glow(c, path, paint, Neon.ORANGE, Neon.dp(getContext(), 1.6f));
        c.restore();
    }

    private float x(int i, float w) { return w * (SIZE - count + i) / (SIZE - 1); }

    private float y(int v, float h) { return h * (1 - Math.min(1f, v / (float) max)); }
}
