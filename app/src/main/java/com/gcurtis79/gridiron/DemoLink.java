// SPDX-License-Identifier: GPL-3.0-or-later
package com.gcurtis79.gridiron;

import android.os.Handler;
import android.os.Looper;
import java.util.HashMap;
import java.util.Map;

/** A simulated iron, for trying the app without hardware. */
final class DemoLink implements Link {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Listener listener;
    private final Map<Integer, Integer> values = new HashMap<>();
    private double tip = 24;
    private int ticks;

    DemoLink(Listener listener) {
        this.listener = listener;
        for (Iron.Def[] g : Iron.DEFS) for (Iron.Def d : g) values.put(d.index, d.min);
        int[][] v = {{0, 320}, {1, 150}, {2, 6}, {4, 33}, {5, 90}, {6, 2}, {7, 7}, {8, 1}, {9, 2},
            {11, 10}, {12, 1}, {15, 0}, {16, 1}, {22, 420}, {26, 10}, {27, 1}, {28, 7}, {32, 20},
            {34, 51}, {35, 1}, {37, 1}, {38, 1}, {19, 4}, {20, 1}};
        for (int[] p : v) values.put(p[0], p[1]);
        handler.post(() -> {
            for (Map.Entry<Integer, Integer> e : new HashMap<>(values).entrySet()) {
                listener.onSetting(e.getKey(), e.getValue());
            }
            listener.onReady("Demo iron", "Simulated");
            tick();
        });
    }

    private void tick() {
        ticks++;
        int target = values.get(Iron.SET_TEMP);
        double gap = Math.max(24, target) - tip;
        tip += Iron.clamp((int) (gap * 10), -60, 220) / 10.0 * .6 + Math.sin(ticks * .9) * .7;
        Iron.Live l = new Iron.Live();
        l.tipC = (int) Math.round(tip);
        l.setpoint = target;
        l.volts = 20.1f;
        l.handleC = 27.4f + Math.min(ticks, 60) * .05f;
        l.source = 2;
        l.ohms = 6.2f;
        l.uptime = ticks / 2f;
        l.lastMove = l.uptime - ticks % 7 / 2f;
        l.maxC = 450;
        l.mode = 1;
        l.watts = (float) Math.max(0, Math.min(62, 6 + gap * 1.6));
        l.pwm = (int) (l.watts / 65 * 255);
        listener.onLive(l);
        handler.postDelayed(this::tick, 500);
    }

    @Override public boolean has(int index) { return values.containsKey(index); }

    @Override public void write(int index, int value) {
        values.put(index, value);
        listener.onSetting(index, value);
    }

    @Override public void writeNow(int index, int value) { write(index, value); }

    @Override public void read(int index) { listener.onSetting(index, values.get(index)); }

    @Override public void save() { listener.onSaved(); }

    @Override public void close() { handler.removeCallbacksAndMessages(null); }
}
