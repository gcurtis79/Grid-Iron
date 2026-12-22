// SPDX-License-Identifier: GPL-3.0-or-later
package com.gcurtis79.gridiron;

import static org.junit.Assert.*;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

public class IronTest {
    @Test public void settingUuids() {
        assertEquals("f6d70000-5a10-4eba-aa55-33e27f9bc533", Iron.setting(0).toString());
        assertEquals("f6d70035-5a10-4eba-aa55-33e27f9bc533", Iron.setting(53).toString());
        assertEquals("f6d7ffff-5a10-4eba-aa55-33e27f9bc533", Iron.setting(Iron.SAVE).toString());
        assertEquals(53, Iron.settingIndex(Iron.setting(53)));
        assertEquals(-1, Iron.settingIndex(Iron.BULK_LIVE));
    }

    @Test public void hardwareNameDropsTheSerial() {
        assertEquals("Acme", Iron.hardware("Acme-1A2B3C4"));
        assertEquals("Acme X2", Iron.hardware("Acme X2"));
        assertEquals("IronOS iron", Iron.hardware(null));
        assertEquals("IronOS iron", Iron.hardware(" "));
    }

    @Test public void encodesLittleEndian() {
        assertArrayEquals(new byte[] {0x40, 0x01}, Iron.encode(320));
        assertEquals(850, Iron.decode(Iron.encode(850)));
    }

    @Test public void parsesBulk() {
        int[] v = {318, 320, 201, 312, 128, 2, 62, 1234, 1200, 450, 9000, 5, 1, 456};
        ByteBuffer b = ByteBuffer.allocate(56).order(ByteOrder.LITTLE_ENDIAN);
        for (int x : v) b.putInt(x);
        Iron.Live l = Iron.Live.parse(b.array());
        assertEquals(318, l.tipC);
        assertEquals(320, l.setpoint);
        assertEquals(20.1f, l.volts, .001);
        assertEquals(31.2f, l.handleC, .001);
        assertEquals(6.2f, l.ohms, .001);
        assertEquals(1, l.mode);
        assertEquals(45.6f, l.watts, .001);
        assertNull(Iron.Live.parse(new byte[20]));
    }

    @Test public void tapSwitchesHeat() {
        assertEquals(Iron.Tap.TURN_OFF, Iron.tap(1, false));
        assertEquals(Iron.Tap.TURN_OFF, Iron.tap(3, false));
        assertEquals(Iron.Tap.TURN_ON, Iron.tap(1, true));
        assertEquals(Iron.Tap.RESTORE_ONLY, Iron.tap(0, true));
        assertEquals(Iron.Tap.START_ON_IRON, Iron.tap(0, false));
        assertEquals(Iron.Tap.PROFILE, Iron.tap(6, false));
        assertTrue(Iron.isOff(10, false));
        assertTrue(Iron.isOff(50, true));
        assertFalse(Iron.isOff(Iron.minHeat(false), false));
        assertFalse(Iron.isOff(Iron.minHeat(true), true));
    }

    @Test public void convertsBetweenUnits() {
        assertEquals(608, Iron.convert(320, false, true));
        assertEquals(320, Iron.convert(608, true, false));
        assertEquals(320, Iron.convert(320, false, false));
        for (int c = 10; c <= 450; c++) assertEquals(c, Iron.convert(Iron.convert(c, false, true), true, false));
    }

    @Test public void steppingInTheOtherUnitNeverSticks() {
        for (Iron.Def d : new Iron.Def[] {Iron.DEFS[0][0], Iron.DEFS[1][0]}) {
            for (boolean ironF : new boolean[] {false, true}) {
                boolean boost = d.index == Iron.BOOST_TEMP;
                int lo = boost ? 0 : Iron.minTemp(ironF);
                int hi = boost ? Iron.maxTemp(ironF) : ironF ? 580 : 300;
                int v = lo;
                for (int i = 0; i < 200; i++) {
                    int n = Iron.stepTemp(d, v, 1, ironF, !ironF);
                    assertTrue(d.label + " up from " + v, n > v || v == hi);
                    assertTrue(n <= hi);
                    v = n;
                }
                assertEquals(hi, v);
                for (int i = 0; i < 200; i++) {
                    int n = Iron.stepTemp(d, v, -1, ironF, !ironF);
                    assertTrue(d.label + " down from " + v, n < v || v == lo);
                    if (boost) assertTrue(n == 0 || n >= (ironF ? 480 : 250));
                    v = n;
                }
                assertEquals(lo, v);
            }
        }
    }

    @Test public void boostSkipsInvalidGap() {
        Iron.Def d = Iron.DEFS[0][0];
        assertEquals(0, d.next(250, -1, false));
        assertEquals(250, d.next(0, 1, false));
        assertEquals(480, d.next(0, 1, true));
        assertEquals(450, d.next(450, 1, false));
    }

    @Test public void everySettingStaysInRange() {
        Set<Integer> seen = new HashSet<>();
        for (Iron.Def[] g : Iron.DEFS) for (Iron.Def d : g) {
            assertTrue("duplicate " + d.index, seen.add(d.index));
            if (d.fmt == Iron.Fmt.TEMP) continue;
            int v = d.min;
            for (int i = 0; i < 300; i++) {
                v = d.next(v, i < 150 ? 1 : -1, false);
                assertTrue(d.label, v >= d.min && v <= d.max);
                assertNotNull(d.show(v, false));
            }
        }
        // Changing these from the app could mislead the heater or lock the app out.
        assertFalse(seen.contains(Iron.UNIT_F));
        assertFalse(seen.contains(Iron.BLE_MODE));
    }
}
