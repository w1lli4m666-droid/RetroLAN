// SPDX-License-Identifier: GPL-2.0-or-later
package com.retrolan.tv;

import java.util.Arrays;

public final class PcmResamplerTest {
    private static void check(boolean ok, String test) {
        if (!ok) throw new AssertionError(test);
    }

    private static short[] render(short[] wave, int from, int to, boolean split) {
        PcmResampler src = new PcmResampler(from, to);
        short[] out = new short[src.maxSamples(wave.length)];
        int written = 0, cursor = 0;
        while (cursor < wave.length) {
            int step = Math.min(wave.length - cursor, split ? 2 * (cursor % 173 + 1) : wave.length);
            short[] buf = new short[src.maxSamples(step)];
            int got = src.convert(Arrays.copyOfRange(wave, cursor, cursor + step), step, buf);
            System.arraycopy(buf, 0, out, written, got);
            written += got;
            cursor += step;
        }
        return Arrays.copyOf(out, written);
    }

    private static void checkPair(int from, int to) {
        short[] wave = new short[from * 2 * 3];
        for (int i=0; i<wave.length/2; i++) {
            short v = (short)(28000 * Math.sin(2 * Math.PI * 1000 * i / from));
            wave[2*i] = v;
            wave[2*i+1] = (short)-v;
        }
        short[] one = render(wave, from, to, false);
        short[] chunks = render(wave, from, to, true);
        check(Arrays.equals(one, chunks), "arbitrary chunk boundaries change PCM");
        check(Math.abs(one.length/2 - to*3) <= 2, "wrong duration");
        int crossings = 0;
        for (int i=2; i<one.length; i+=2) {
            check(one[i]+one[i+1]==0, "channels in opposite phase should remain opposite");
            if (one[i-2] <= 0 && one[i] > 0) crossings++;
        }
        check(Math.abs(crossings-3000) <= 1, "wrong pitch: " + crossings);
        check(one[2] != 0, "silence");
    }

    public static void main(String[] args) {
        PcmResampler sample = new PcmResampler(32000, 64000);
        short[] data = { 0,0, 32000,-32000, -32768,32767 };
        short[] out = new short[sample.maxSamples(data.length)];
        int n = sample.convert(data, data.length, out);
        check(n == 8, "exact 2:1 sample count");
        check(out[2] == 16000 && out[3] == -16000, "linear interpolation");
        check(out[4] == 32000 && out[5] == -32000, "source sample");
        check(out[6] == -384 && out[7] == 383, "linear full-swing");
        checkPair(32768, 44100);
        checkPair(32768, 48000);
        checkPair(48000, 44100);
        checkPair(44100, 48000);
        checkPair(48000, 48000);
        System.out.println("PASS PCM: duration, 1 kHz pitch, both channels, exact chunk continuity and bounds");
    }
}
