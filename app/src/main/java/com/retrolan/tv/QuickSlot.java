// SPDX-License-Identifier: GPL-2.0-or-later
package com.retrolan.tv;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.zip.CRC32;

/** One private quick slot per ROM. Battery files are never read or written here. */
final class QuickSlot {
    static final int MAX_PACKET = 1200 * 1024;  // Must match STATE_PACKET_MAX.
    private static final int MAGIC = 0x524c5354;   // RLST
    private static final int FORMAT = 1;
    private static final int HEADER = 4 + 4 + 8 + 32 + 4 + 4;
    private static final long NES_CORE = 0x00000000fb919fb1L;
    private static final long GBA_CORE = 0x0000000026b78841L;
    final File file;
    private final File rom;
    private final long core;
    private byte[] identity; // accessed only by the per-game, single-flight I/O worker

    interface Guard { boolean active(); }

    QuickSlot(File dir, File rom, boolean gba) {
        this.file = new File(dir, "quick-v1.rls");
        this.rom = rom;
        core = gba ? GBA_CORE : NES_CORE;
    }

    boolean present() { return file.isFile(); }

    private static void checkActive(Guard guard) throws IOException {
        if (!guard.active()) throw new IOException("Quick state operation cancelled");
    }

    private byte[] romId(Guard guard) throws IOException {
        if (identity != null) return identity;
        final MessageDigest md;
        try { md = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IOException(e); }
        FileInputStream in = new FileInputStream(rom);
        try {
            byte[] b = new byte[32 * 1024];
            int length;
            while ((length = in.read(b)) > 0) {
                checkActive(guard);
                md.update(b, 0, length);
            }
        } finally { in.close(); }
        identity = md.digest();
        return identity;
    }

    private static int checksum(byte[] packet) {
        CRC32 crc = new CRC32();
        crc.update(packet, 0, packet.length);
        return (int)crc.getValue();
    }

    byte[] read(Guard guard) throws IOException {
        if (!file.isFile()) return null;
        long diskSize = file.length();
        if (diskSize <= HEADER || diskSize > HEADER + MAX_PACKET) throw new IOException("Bad quick state length");
        checkActive(guard);
        final byte[] id = romId(guard);
        DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(file)));
        try {
            if (in.readInt() != MAGIC || in.readInt() != FORMAT || in.readLong() != core)
                throw new IOException("Quick state format/core mismatch");
            byte[] savedId = new byte[32];
            in.readFully(savedId);
            if (!Arrays.equals(savedId, id)) throw new IOException("Quick state ROM mismatch");
            int size = in.readInt();
            int crc = in.readInt();
            if (size <= 0 || size > MAX_PACKET || diskSize != HEADER + size)
                throw new IOException("Bad quick state packet length");
            byte[] bytes = new byte[size];
            in.readFully(bytes);
            if (in.read() != -1 || crc != checksum(bytes)) throw new IOException("Quick state checksum mismatch");
            checkActive(guard);
            return bytes;
        } finally { in.close(); }
    }

    void write(byte[] packet, Guard guard) throws IOException {
        if (packet == null || packet.length == 0 || packet.length > MAX_PACKET)
            throw new IOException("Bad quick state payload");
        checkActive(guard);
        byte[] id = romId(guard);
        File temporary = File.createTempFile("quick-", ".tmp", file.getParentFile());
        try {
            FileOutputStream stream = new FileOutputStream(temporary);
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(stream));
            try {
                out.writeInt(MAGIC);
                out.writeInt(FORMAT);
                out.writeLong(core);
                out.write(id);
                out.writeInt(packet.length);
                out.writeInt(checksum(packet));
                out.write(packet);
                out.flush();
                stream.getFD().sync();
            } finally { out.close(); }
            checkActive(guard);
            if (!temporary.renameTo(file)) throw new IOException("Quick state replace failed");
        } finally {
            // Only the new temp file is touched on failures; the prior slot remains intact.
            temporary.delete();
        }
    }
}
