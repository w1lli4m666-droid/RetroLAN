// SPDX-License-Identifier: GPL-2.0-or-later
package com.retrolan.tv;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.Arrays;

public final class TimelineSupportTest {
    private static final QuickSlot.Guard ALWAYS = new QuickSlot.Guard() {
        @Override public boolean active() { return true; }
    };
    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    private static void expectBad(QuickSlot slot) throws IOException {
        try {
            slot.read(ALWAYS);
        } catch (IOException expected) {
            return;
        }
        throw new AssertionError("Corrupt or incompatible state was accepted");
    }
    private static void writeRom(File rom, int value) throws IOException {
        RandomAccessFile f = new RandomAccessFile(rom, "rw");
        try { f.setLength(0); f.writeInt(value); } finally { f.close(); }
    }
    private static void testSlot(File dir) throws IOException {
        File game = new File(dir, "a.nes"), another = new File(dir, "b.nes");
        writeRom(game, 17);
        writeRom(another, 18);
        QuickSlot slot = new QuickSlot(dir, game, false);
        File old = slot.file;
        old.delete();
        byte[] data = {9,8,7,6,5,4,3,2,1};
        require(slot.read(ALWAYS) == null, "should not have a save");
        slot.write(data, ALWAYS);
        require(Arrays.equals(data, slot.read(ALWAYS)), "quick save didn't round-trip");
        expectBad(new QuickSlot(dir, another, false));
        expectBad(new QuickSlot(dir, game, true));
        try {
            slot.write(new byte[] {99,1}, new QuickSlot.Guard() {
                private int reads;
                @Override public boolean active() { return reads++ == 0; }
            });
            throw new AssertionError("Should abort before committing a cancelled save");
        } catch (IOException expected) { }
        require(Arrays.equals(data, slot.read(ALWAYS)), "cancelled write destroyed prior save");
        RandomAccessFile corrupt = new RandomAccessFile(old, "rw");
        try { corrupt.seek(corrupt.length() - 1); corrupt.write(0); } finally { corrupt.close(); }
        expectBad(slot);
        slot.write(data, ALWAYS);
        corrupt = new RandomAccessFile(old, "rw");
        try { corrupt.setLength(QuickSlot.MAX_PACKET + 1000); } finally { corrupt.close(); }
        expectBad(slot);
        require(old.delete(), "clean generated slot");
    }
    private static void testHistory() {
        TimelineBuffer history = new TimelineBuffer();
        for (int i=0; i<100; ++i) {
            byte[] data = new byte[258000];
            data[0] = (byte)i;
            history.add(i * TimelineBuffer.INTERVAL_NS, data);
            require(history.bytes() <= TimelineBuffer.MAX_BYTES, "history exceeded memory cap");
            require(history.seconds(i * TimelineBuffer.INTERVAL_NS) <= 10, "history exceeded time cap");
        }
        long end = 100 * TimelineBuffer.INTERVAL_NS;
        TimelineBuffer.Entry previous = history.previous(end);
        require(previous != null && previous.data[0] == 99 && previous.gameTime < end, "wrong predecessor");
        previous = history.previous(previous.gameTime);
        require(previous != null && previous.data[0] == 98, "second rewind did not move backward");
        long restart = previous.gameTime + TimelineBuffer.INTERVAL_NS;
        history.add(restart, new byte[] {111});
        require(history.previous(restart+1).data[0] == 111, "discarded future was not replaced by new branch");
        history.expire(restart + TimelineBuffer.WINDOW_NS * 2);
        require(history.bytes() == 0 && history.previous(restart) == null, "history did not expire");
    }
    public static void main(String[] args) throws IOException {
        File dir = new File(args[0]);
        require(dir.isDirectory() || dir.mkdirs(), "cannot make test dir");
        testSlot(dir);
        testHistory();
        System.out.println("PASS timeline support: slot atomics, checksum, header/core/ROM identity and size guard; ring cap, age, seek and branching");
    }
}
