// SPDX-License-Identifier: GPL-3.0-or-later
package com.gcurtis79.gridiron;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothStatusCodes;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Talks to a real iron. Android allows one Bluetooth request at a time, so requests are queued.
 * IronOS has no notifications, so live data is polled.
 */
@SuppressLint("MissingPermission") // MainActivity checks permissions before creating this.
final class BleLink implements Link {
    private static final int POLL_MS = 500, OP_TIMEOUT_MS = 6000, CONNECT_TIMEOUT_MS = 15000;
    private static final int MAX_ATTEMPTS = 5;

    private static final class Op {
        final BluetoothGattCharacteristic ch;
        final byte[] write;

        Op(BluetoothGattCharacteristic ch, byte[] write) { this.ch = ch; this.write = write; }
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Context context;
    private final BluetoothDevice device;
    private final Listener listener;
    private final ArrayDeque<Op> queue = new ArrayDeque<>();
    private final TreeMap<Integer, BluetoothGattCharacteristic> settings = new TreeMap<>();

    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic live;
    private Op current;
    private String firmware = "";
    private boolean closed, discovering, ready;
    private int attempts, polls;

    private final Runnable timeout = () -> lost("The iron stopped responding");
    private final Runnable poll = this::poll;
    private final Runnable discover = this::discover;

    BleLink(Context context, BluetoothDevice device, Listener listener) {
        this.context = context.getApplicationContext();
        this.device = device;
        this.listener = listener;
        handler.post(this::connect);
    }

    private void connect() {
        if (closed) return;
        attempts++;
        listener.onStatus(attempts == 1 ? "Connecting…" : "Reconnecting, try " + attempts + "…");
        handler.postDelayed(timeout, CONNECT_TIMEOUT_MS);
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE);
    }

    private void lost(String reason) {
        if (closed) return;
        handler.removeCallbacksAndMessages(null);
        queue.clear();
        settings.clear();
        current = null;
        live = null;
        discovering = false;
        ready = false;
        polls = 0;
        if (gatt != null) {
            gatt.disconnect();
            gatt.close();
            gatt = null;
        }
        if (attempts >= MAX_ATTEMPTS) {
            closed = true;
            listener.onClosed(reason);
        } else {
            listener.onStatus("Signal lost, retrying…");
            handler.postDelayed(this::connect, 1200);
        }
    }

    /** Runs on the main thread, and ignores callbacks from a connection that was dropped. */
    private void on(BluetoothGatt from, Runnable work) {
        handler.post(() -> { if (!closed && from == gatt) work.run(); });
    }

    private final BluetoothGattCallback callback = new BluetoothGattCallback() {
        @Override public void onConnectionStateChange(BluetoothGatt g, int status, int state) {
            on(g, () -> {
                if (state == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                    handler.removeCallbacks(timeout);
                    handler.postDelayed(timeout, CONNECT_TIMEOUT_MS);
                    listener.onStatus("Reading the iron…");
                    // A larger packet fits a whole live reading. Carry on if it is not agreed.
                    g.requestMtu(185);
                    handler.postDelayed(discover, 1500);
                } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                    lost("Disconnected from the iron");
                }
            });
        }

        @Override public void onMtuChanged(BluetoothGatt g, int mtu, int status) {
            on(g, () -> {
                handler.removeCallbacks(discover);
                discover();
            });
        }

        @Override public void onServicesDiscovered(BluetoothGatt g, int status) {
            on(g, () -> found(status));
        }

        @Override public void onCharacteristicRead(BluetoothGatt g, BluetoothGattCharacteristic c,
                byte[] value, int status) {
            on(g, () -> finishRead(c.getUuid(), value, status));
        }

        @SuppressWarnings("deprecation") // Android 12 and older call this one.
        @Override public void onCharacteristicRead(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
            byte[] value = c.getValue();
            on(g, () -> finishRead(c.getUuid(), value, status));
        }

        @Override public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
            on(g, () -> finishWrite(c.getUuid(), status));
        }
    };

    private void discover() {
        if (discovering || gatt == null) return;
        discovering = true;
        if (!gatt.discoverServices()) lost("Could not read the iron's services");
    }

    private void found(int status) {
        BluetoothGattService bulk = gatt.getService(Iron.SVC_BULK);
        BluetoothGattService set = gatt.getService(Iron.SVC_SETTINGS);
        live = bulk == null ? null : bulk.getCharacteristic(Iron.BULK_LIVE);
        if (status != BluetoothGatt.GATT_SUCCESS || live == null || set == null) {
            attempts = status == BluetoothGatt.GATT_SUCCESS ? MAX_ATTEMPTS : attempts;
            lost("This device does not look like an iron running IronOS");
            return;
        }
        handler.removeCallbacks(timeout);
        for (BluetoothGattCharacteristic c : set.getCharacteristics()) {
            int index = Iron.settingIndex(c.getUuid());
            if (index >= 0) settings.put(index, c);
        }
        // The unit and the Bluetooth mode come first: the controls depend on them.
        read(Iron.UNIT_F);
        read(Iron.BLE_MODE);
        read(Iron.SET_TEMP);
        BluetoothGattCharacteristic build = bulk.getCharacteristic(Iron.BULK_BUILD);
        if (build != null) queue.add(new Op(build, null));
        queue.add(new Op(live, null));
        for (Iron.Def[] group : Iron.DEFS) for (Iron.Def d : group) read(d.index);
        next();
    }

    private void poll() {
        if (live == null) return;
        if (polls++ % 4 == 0) read(Iron.UNIT_F); // It can be changed on the iron itself.
        queue.add(new Op(live, null));
        next();
    }

    @SuppressWarnings("deprecation")
    private void next() {
        if (current != null || gatt == null || queue.isEmpty()) return;
        current = queue.poll();
        boolean started;
        if (current.write == null) {
            started = gatt.readCharacteristic(current.ch);
        } else if (Build.VERSION.SDK_INT >= 33) {
            started = gatt.writeCharacteristic(current.ch, current.write,
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS;
        } else {
            current.ch.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
            current.ch.setValue(current.write);
            started = gatt.writeCharacteristic(current.ch);
        }
        if (started) handler.postDelayed(timeout, OP_TIMEOUT_MS);
        else lost("Bluetooth is not responding");
    }

    private boolean finish(UUID uuid, boolean write) {
        if (current == null || !current.ch.getUuid().equals(uuid) || (current.write != null) != write) return false;
        handler.removeCallbacks(timeout);
        current = null;
        return true;
    }

    private void finishRead(UUID uuid, byte[] value, int status) {
        if (!finish(uuid, false)) return;
        boolean ok = status == BluetoothGatt.GATT_SUCCESS && value != null;
        if (uuid.equals(Iron.BULK_LIVE)) {
            Iron.Live l = ok ? Iron.Live.parse(value) : null;
            if (l != null) {
                if (!ready) {
                    ready = true;
                    attempts = 0;
                    listener.onReady(Iron.hardware(device.getName()), firmware);
                }
                if (!writeQueued(Iron.SET_TEMP)) listener.onSetting(Iron.SET_TEMP, l.setpoint);
                listener.onLive(l);
            }
            handler.removeCallbacks(poll);
            handler.postDelayed(poll, POLL_MS);
        } else if (uuid.equals(Iron.BULK_BUILD)) {
            if (ok) firmware = new String(value, StandardCharsets.US_ASCII).replace("\0", "").trim();
        } else {
            int index = Iron.settingIndex(uuid);
            // Skip an old value if a newer one is waiting to be sent.
            if (ok && value.length >= 2 && index >= 0 && !writeQueued(index)) {
                listener.onSetting(index, Iron.decode(value));
            }
        }
        next();
    }

    private void finishWrite(UUID uuid, int status) {
        if (!finish(uuid, true)) return;
        int index = Iron.settingIndex(uuid);
        if (status != BluetoothGatt.GATT_SUCCESS) listener.onWriteFailed(index);
        else if (index == Iron.SAVE) listener.onSaved();
        // Read it back, because the iron limits values to its own range.
        if (index != Iron.SAVE) queue.addFirst(new Op(settings.get(index), null));
        next();
    }

    private boolean writeQueued(int index) {
        BluetoothGattCharacteristic c = settings.get(index);
        for (Op op : queue) if (op.write != null && op.ch == c) return true;
        return false;
    }

    @Override public boolean has(int index) { return settings.containsKey(index); }

    @Override public void read(int index) {
        if (has(index)) queue.add(new Op(settings.get(index), null));
        next();
    }

    @Override public void write(int index, int value) {
        if (has(index)) queue.add(new Op(settings.get(index), Iron.encode(value)));
        else listener.onWriteFailed(index);
        next();
    }

    @Override public void writeNow(int index, int value) {
        if (!has(index)) {
            listener.onWriteFailed(index);
            return;
        }
        BluetoothGattCharacteristic c = settings.get(index);
        queue.removeIf(op -> op.ch == c);
        queue.addFirst(new Op(c, Iron.encode(value)));
        next();
    }

    @Override public void save() { write(Iron.SAVE, 1); }

    @Override public void close() {
        closed = true;
        handler.removeCallbacksAndMessages(null);
        if (gatt != null) {
            gatt.disconnect();
            gatt.close();
            gatt = null;
        }
    }
}
