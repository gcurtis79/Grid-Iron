// SPDX-License-Identifier: GPL-3.0-or-later
package com.gcurtis79.gridiron;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Locale;
import java.util.UUID;

/** The IronOS Bluetooth protocol. Has no Android code, so it is unit tested. */
final class Iron {
    static final UUID SVC_BULK = UUID.fromString("9eae1000-9d0d-48c5-aa55-33e27f9bc533");
    static final UUID SVC_SETTINGS = UUID.fromString("f6d80000-5a10-4eba-aa55-33e27f9bc533");
    static final UUID BULK_LIVE = UUID.fromString("9eae1001-9d0d-48c5-aa55-33e27f9bc533");
    static final UUID BULK_BUILD = UUID.fromString("9eae1003-9d0d-48c5-aa55-33e27f9bc533");

    static final int SET_TEMP = 0, SLEEP_TEMP = 1, UNIT_F = 15, BOOST_TEMP = 22, BLE_MODE = 37;
    static final int SAVE = 0xFFFF;

    static UUID setting(int index) {
        return UUID.fromString(String.format(Locale.ROOT, "f6d7%04x-5a10-4eba-aa55-33e27f9bc533", index));
    }

    /** Index of a settings characteristic, or -1 if the UUID is not one. */
    static int settingIndex(UUID uuid) {
        int index = (int) (uuid.getMostSignificantBits() >>> 32) & 0xFFFF;
        return setting(index).equals(uuid) ? index : -1;
    }

    /** The hardware name an iron reports, without the serial number that IronOS adds to it. */
    static String hardware(String bluetoothName) {
        String s = bluetoothName == null ? "" : bluetoothName.trim().replaceFirst("[-_ ][0-9A-Fa-f]{6,12}$", "");
        return s.isEmpty() ? "IronOS iron" : s;
    }

    static byte[] encode(int value) {
        return new byte[] {(byte) value, (byte) (value >> 8)};
    }

    static int decode(byte[] b) {
        return (b[0] & 0xFF) | (b[1] & 0xFF) << 8;
    }

    static int toUnit(int celsius, boolean fahrenheit) {
        return fahrenheit ? Math.round(celsius * 9f / 5f + 32) : celsius;
    }

    static int convert(int v, boolean fromF, boolean toF) {
        if (fromF == toF) return v;
        return toF ? Math.round(v * 9f / 5f + 32) : Math.round((v - 32) * 5f / 9f);
    }

    /**
     * Steps a temperature setting in the unit on screen, giving the value in the iron's own unit.
     * If rounding would leave the value where it was, it moves by the iron's own step.
     */
    static int stepTemp(Def d, int raw, int dir, boolean ironF, boolean shownF) {
        if (ironF == shownF) return d.next(raw, dir, ironF);
        int shown = raw == 0 ? 0 : convert(raw, ironF, shownF);
        int next = d.next(shown, dir, shownF);
        if (next != 0) {
            int lo = d.index == BOOST_TEMP ? (ironF ? 480 : 250) : minTemp(ironF);
            int hi = d.index == SLEEP_TEMP ? (ironF ? 580 : 300) : maxTemp(ironF);
            next = clamp(convert(next, shownF, ironF), lo, hi);
        }
        boolean moved = dir > 0 ? next > raw : next < raw;
        return moved ? next : d.next(raw, dir, ironF);
    }

    static int minTemp(boolean f) { return f ? 50 : 10; }

    static int maxTemp(boolean f) { return f ? 850 : 450; }

    /** The lowest target the app sets while heating. Anything colder is used only to switch the heat off. */
    static int minHeat(boolean f) { return f ? 120 : 50; }

    /** At the firmware's lowest target, below room temperature, the iron stops heating. */
    static boolean isOff(int setpoint, boolean f) { return setpoint <= minTemp(f); }

    enum Tap { TURN_OFF, TURN_ON, RESTORE_ONLY, START_ON_IRON, PROFILE }

    /**
     * What tapping the gauge can do. Bluetooth can change the target but not the operating mode, so
     * heat can come back only while the iron is still in soldering or sleep mode.
     */
    static Tap tap(int mode, boolean off) {
        if (mode == 6) return Tap.PROFILE; // A profile ignores the normal target.
        boolean idle = mode == 0 || mode >= 9 && mode <= 13;
        if (off) return idle ? Tap.RESTORE_ONLY : Tap.TURN_ON;
        return idle ? Tap.START_ON_IRON : Tap.TURN_OFF;
    }

    static boolean isTemp(int index) {
        return index == SET_TEMP || index == SLEEP_TEMP || index == BOOST_TEMP;
    }

    /** One bulk live reading: 14 little-endian 32-bit values. */
    static final class Live {
        int tipC, setpoint, pwm, source, maxC, mode;
        float volts, handleC, ohms, uptime, lastMove, watts;

        static Live parse(byte[] raw) {
            if (raw == null || raw.length < 56) return null;
            ByteBuffer b = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
            Live l = new Live();
            l.tipC = b.getInt(0);
            l.setpoint = b.getInt(4);
            l.volts = b.getInt(8) / 10f;
            l.handleC = b.getInt(12) / 10f;
            l.pwm = b.getInt(16);
            l.source = b.getInt(20);
            l.ohms = b.getInt(24) / 10f;
            l.uptime = b.getInt(28) / 10f;
            l.lastMove = b.getInt(32) / 10f;
            l.maxC = b.getInt(36);
            l.mode = b.getInt(48);
            l.watts = b.getInt(52) / 10f;
            return l;
        }

        boolean heating() { return mode == 1 || mode == 2 || mode == 6; }

        String modeName() {
            switch (mode) {
                case 0: return "IDLE";
                case 1: return "SOLDERING";
                case 2: return "BOOST";
                case 3: return "SLEEPING";
                case 4: return "IN MENU";
                case 5: case 8: return "DEBUG";
                case 6: return "PROFILE";
                case 7: return "ADJUSTING";
                case 9: return "THERMAL RUNAWAY";
                case 10: case 11: case 12: case 13: return "STARTING";
                case 14: return "HIBERNATING";
                default: return "MODE " + mode;
            }
        }

        String sourceName() {
            switch (source) {
                case 0: return "DC";
                case 1: return "QC";
                case 2: case 3: return "USB-PD";
                default: return "?";
            }
        }
    }

    enum Fmt { PLAIN, TENTHS, TEMP, SLEEP_TIME, OFF_AT_ZERO, BRIGHTNESS, TIMES_5, TIMES_2_5, TIMES_250 }

    /** A setting shown in the app. With options it is a choice, otherwise a number. */
    static final class Def {
        final int index, min, max, step;
        final String label, unit;
        final Fmt fmt;
        final String[] options;

        Def(int index, String label, int min, int max, int step, Fmt fmt, String unit) {
            this.index = index; this.label = label; this.min = min; this.max = max;
            this.step = step; this.fmt = fmt; this.unit = unit; this.options = null;
        }

        Def(int index, String label, String... options) {
            this.index = index; this.label = label; this.min = 0; this.max = options.length - 1;
            this.step = 1; this.fmt = Fmt.PLAIN; this.unit = ""; this.options = options;
        }

        int next(int value, int dir, boolean f) {
            if (options != null) {
                int n = options.length;
                return value >= n ? 0 : (value + dir + n) % n;
            }
            if (fmt == Fmt.TEMP) {
                int lo = minTemp(f), hi = maxTemp(f);
                if (index == SLEEP_TEMP) hi = f ? 580 : 300;
                if (index == BOOST_TEMP) {
                    lo = f ? 480 : 250;
                    // Zero turns boost off. Nothing between zero and the minimum is valid.
                    if (dir < 0 && value <= lo) return 0;
                    if (dir > 0 && value < lo) return lo;
                }
                return clamp(value + dir * (f ? 10 : 5), lo, hi);
            }
            return clamp(value + dir * step, min, max);
        }

        String show(int v, boolean f) {
            if (options != null) return v >= 0 && v < options.length ? options[v] : String.valueOf(v);
            switch (fmt) {
                case TENTHS: return String.format(Locale.ROOT, "%.1f%s", v / 10f, unit);
                case TEMP: return v == 0 ? "Off" : v + (f ? "°F" : "°C");
                case SLEEP_TIME: return v == 0 ? "Off" : v < 6 ? v * 10 + " s" : (v - 5) + " min";
                case OFF_AT_ZERO: return v == 0 ? "Off" : v + unit;
                case BRIGHTNESS: return String.valueOf((v + 24) / 25);
                case TIMES_5: return v == 0 ? "Off" : v * 5 + unit;
                case TIMES_2_5: return String.format(Locale.ROOT, "%.1f%s", v * 2.5f, unit);
                case TIMES_250: return v * 250 + unit;
                default: return v + unit;
            }
        }
    }

    static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    private static Def onOff(int index, String label) { return new Def(index, label, "Off", "On"); }

    static final String[] GROUPS = {"SOLDERING", "SLEEP", "POWER", "DISPLAY"};
    static final Def[][] DEFS = {
        {
            new Def(BOOST_TEMP, "Boost temperature", 0, 850, 5, Fmt.TEMP, ""),
            new Def(10, "Heat on power-up", "Off", "Solder", "Sleep temp", "Standby"),
            new Def(27, "Button step, short press", 1, 50, 1, Fmt.PLAIN, "°"),
            new Def(26, "Button step, long press", 5, 90, 5, Fmt.PLAIN, "°"),
            new Def(17, "Button lock", "Off", "Boost only", "Full"),
            onOff(25, "Swap + and − buttons"),
        },
        {
            new Def(SLEEP_TEMP, "Sleep temperature", 10, 850, 5, Fmt.TEMP, ""),
            new Def(2, "Sleep after", 0, 15, 1, Fmt.SLEEP_TIME, ""),
            new Def(11, "Shut down after", 0, 60, 1, Fmt.OFF_AT_ZERO, " min"),
            new Def(7, "Motion sensitivity", 0, 9, 1, Fmt.OFF_AT_ZERO, ""),
            new Def(28, "Magnet stand sensitivity", 0, 9, 1, Fmt.OFF_AT_ZERO, ""),
            new Def(53, "Magnet stand sleep after", 0, 12, 1, Fmt.TIMES_5, " s"),
        },
        {
            new Def(24, "Power limit", 0, 120, 5, Fmt.OFF_AT_ZERO, " W"),
            new Def(3, "Battery cutoff", "Off (DC)", "3S", "4S", "5S", "6S"),
            new Def(4, "Minimum volts per cell", 24, 38, 1, Fmt.TENTHS, " V"),
            new Def(5, "QC voltage", 90, 220, 2, Fmt.TENTHS, " V"),
            new Def(38, "USB-PD mode", "No dynamic", "Default", "Safe"),
            new Def(32, "USB-PD timeout", 0, 50, 1, Fmt.TENTHS, " s"),
            new Def(18, "Keep-awake pulse", 0, 99, 1, Fmt.TENTHS, " W"),
            new Def(19, "Pulse interval", 1, 9, 1, Fmt.TIMES_2_5, " s"),
            new Def(20, "Pulse length", 1, 9, 1, Fmt.TIMES_250, " ms"),
        },
        {
            new Def(6, "Screen orientation", "Right hand", "Left hand", "Auto"),
            new Def(34, "Brightness", 1, 101, 25, Fmt.BRIGHTNESS, ""),
            onOff(33, "Invert screen"),
            onOff(13, "Detailed idle screen"),
            onOff(14, "Detailed solder screen"),
            onOff(12, "Flash while cooling"),
            new Def(16, "Scroll speed", "Slow", "Fast"),
            new Def(9, "Animation speed", "Off", "Slow", "Medium", "Fast"),
            onOff(8, "Loop animations"),
            new Def(35, "Boot logo", "Off", "1 s", "2 s", "3 s", "4 s", "5 s", "Loop"),
        },
    };

    private Iron() {}
}
