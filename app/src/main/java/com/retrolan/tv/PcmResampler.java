// SPDX-License-Identifier: GPL-2.0-or-later
package com.retrolan.tv;

/** Interleaved stereo PCM16 converter with exact rational phase across input blocks. */
final class PcmResampler {
    private final int sourceRate, outputRate;
    private int phase, left, right;
    private boolean primed;

    PcmResampler(int sourceRate, int outputRate) {
        if (sourceRate < 8000 || sourceRate > 65535 || outputRate < 8000 || outputRate > 65535)
            throw new IllegalArgumentException("PCM rate outside supported range");
        this.sourceRate = sourceRate;
        this.outputRate = outputRate;
    }

    void reset() { phase = 0; primed = false; }

    int maxSamples(int stereoSamples) {
        return (int)((((long)(stereoSamples / 2) * outputRate + sourceRate - 1) / sourceRate) * 2);
    }

    int convert(short[] in, int samples, short[] out) {
        int written = 0;
        for (int i = 0; i < samples; i += 2) {
            int l = in[i], r = in[i+1];
            if (!primed) {
                primed = true;
            } else {
                while (phase < outputRate) {
                    int old = outputRate - phase;
                    out[written++] = (short)((left * old + l * phase) / outputRate);
                    out[written++] = (short)((right * old + r * phase) / outputRate);
                    phase += sourceRate;
                }
                phase -= outputRate;
            }
            left = l;
            right = r;
        }
        return written;
    }
}
