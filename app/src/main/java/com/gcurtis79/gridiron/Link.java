// SPDX-License-Identifier: GPL-3.0-or-later
package com.gcurtis79.gridiron;

/** A connection to an iron, real or simulated. Everything runs on the main thread. */
interface Link {
    interface Listener {
        void onStatus(String text);
        void onReady(String hardware, String firmware);
        void onLive(Iron.Live live);
        void onSetting(int index, int value);
        void onWriteFailed(int index);
        void onSaved();
        void onClosed(String reason);
    }

    boolean has(int index);
    void write(int index, int value);
    /** Sends ahead of everything else, replacing any older change to the same setting. */
    void writeNow(int index, int value);
    void read(int index);
    void save();
    void close();
}
