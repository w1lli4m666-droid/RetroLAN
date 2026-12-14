// SPDX-License-Identifier: GPL-2.0-or-later
package com.retrolan.tv;

import java.util.ArrayDeque;

/** Keeps the past only, with bounds on run time, item count and heap bytes. */
final class TimelineBuffer {
    static final long WINDOW_NS = 10_000_000_000L;
    static final long INTERVAL_NS = 200_000_000L;
    static final int MAX_BYTES = 6 * 1024 * 1024;
    private static final int MAX_ITEMS = 51;
    static final class Entry {
        final long gameTime;
        final byte[] data;
        Entry(long gameTime, byte[] data) { this.gameTime = gameTime; this.data = data; }
    }

    private final ArrayDeque<Entry> past = new ArrayDeque<Entry>();
    private int bytes;

    void expire(long now) {
        while (!past.isEmpty() && now - past.peekFirst().gameTime > WINDOW_NS)
            bytes -= past.removeFirst().data.length;
    }

    void add(long now, byte[] data) {
        if (data == null || data.length == 0 || data.length > MAX_BYTES) return;
        expire(now);
        // Only add when emulated time advanced. Nothing from a discarded future is retained.
        while (!past.isEmpty() && past.peekLast().gameTime >= now)
            bytes -= past.removeLast().data.length;
        while (!past.isEmpty() && (bytes > MAX_BYTES - data.length || past.size() >= MAX_ITEMS))
            bytes -= past.removeFirst().data.length;
        past.addLast(new Entry(now, data));
        bytes += data.length;
    }

    Entry previous(long now) {
        while (!past.isEmpty()) {
            Entry entry = past.removeLast();
            bytes -= entry.data.length;
            if (entry.gameTime < now) return entry;
        }
        return null;
    }

    int seconds(long now) {
        return past.isEmpty() ? 0 :
                (int)(Math.min(WINDOW_NS, Math.max(0, now - past.peekFirst().gameTime)) / 1_000_000_000L);
    }

    int bytes() { return bytes; }

    void clear() { past.clear(); bytes = 0; }
}
