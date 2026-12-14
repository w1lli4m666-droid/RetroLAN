// SPDX-License-Identifier: GPL-2.0-or-later
package com.retrolan.tv;

import com.retrolan.tv.AppLanguage.Text;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;

/** Single-player NES/GBA emulator view. The TV activity owns navigation and lifecycle. */
public final class NesView extends FrameLayout implements SurfaceHolder.Callback {
    private static final String TAG = "RetroLAN.Emu";
    // FCEUmm is not reentrant. A newly started game waits for a prior game's SRAM flush.
    private static final Object CORE = new Object();
    private final Object display = new Object();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final AtomicInteger phone;
    private final File game, saves;
    private final boolean gba;
    private final File gbaLibrary;
    private final Runnable onExit;
    private final SurfaceView screen;
    private final QuickSlot slot;
    private static final int REWIND = 512;
    private static final long QUICK_MS = 2400;
    private final AtomicBoolean quickBusy = new AtomicBoolean();
    private final AtomicReference<QuickOp> pending = new AtomicReference<QuickOp>();
    private volatile int stateSupport = 0; // 0 loading, 1 available, -1 core doesn't support states
    private volatile int secondsBack;

    private volatile int localKeys;
    private volatile boolean stopped;
    private Thread worker;
    private Surface surface;
    private int generation;

    public NesView(Context context, File rom, File saveDir, AtomicInteger pad, Runnable onExit) {
        super(context);
        this.game = rom;
        this.saves = saveDir;
        this.phone = pad;
        this.gba = rom.getName().endsWith(".gba");
        this.gbaLibrary = gba ? gbaLibrary(context) : null;
        this.slot = new QuickSlot(saveDir, rom, gba);
        this.onExit = onExit;
        setBackgroundColor(Color.BLACK);
        setKeepScreenOn(true);
        setFocusable(true);
        setFocusableInTouchMode(true);
        screen = new SurfaceView(context);
        screen.setFocusable(false);
        screen.getHolder().setFormat(PixelFormat.RGB_565);
        screen.getHolder().setFixedSize(gba ? 240 : 256, gba ? 160 : 240);
        screen.getHolder().addCallback(this);
        addView(screen, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER));
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        requestFocus();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        super.onMeasure(widthSpec, heightSpec);
        int ratioW = gba ? 3 : 4, ratioH = gba ? 2 : 3;
        int w = Math.min(getMeasuredWidth(), getMeasuredHeight() * ratioW / ratioH);
        int h = Math.min(getMeasuredHeight(), getMeasuredWidth() * ratioH / ratioW);
        screen.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                       MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int bit;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_UP: bit = 16; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: bit = 32; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: bit = 64; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: bit = 128; break;
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_Z: bit = 256; break;
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_X: bit = 1; break;
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_ENTER: bit = 8; break;
            case KeyEvent.KEYCODE_BUTTON_SELECT:
            case KeyEvent.KEYCODE_SPACE: bit = 4; break;
            case KeyEvent.KEYCODE_BUTTON_L1:
            case KeyEvent.KEYCODE_Q: if (!gba) return super.dispatchKeyEvent(e); bit = 1024; break;
            case KeyEvent.KEYCODE_MEDIA_REWIND:
            case KeyEvent.KEYCODE_R: bit = REWIND; break;
            case KeyEvent.KEYCODE_BUTTON_R1:
            case KeyEvent.KEYCODE_W: if (!gba) return super.dispatchKeyEvent(e); bit = 2048; break;
            default: return super.dispatchKeyEvent(e);
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN) localKeys |= bit;
        else if (e.getAction() == KeyEvent.ACTION_UP) localKeys &= ~bit;
        return true;
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus) localKeys = 0;
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        synchronized (display) {
            if (stopped) return;
            surface = holder.getSurface();
            generation++;
            if (worker == null) {
                worker = new Thread(new Runnable() {
                    @Override public void run() {
                        synchronized (CORE) {
                            if (!stopped) play();
                        }
                    }
                }, "RetroLAN-Emulation");
                worker.start();
            }
            display.notifyAll();
        }
    }

    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}

    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        // Wait for any outstanding native frame to release its ANativeWindow buffer.
        synchronized (display) { surface = null; }
        localKeys = 0;
    }

    private final class QuickOp implements QuickSlot.Guard {
        final boolean load;
        final long deadline = SystemClock.elapsedRealtime() + QUICK_MS;
        final CountDownLatch handled = new CountDownLatch(1), done = new CountDownLatch(1);
        volatile byte[] packet;
        volatile String frameResult = "busy", result = "busy";
        volatile boolean cancelled;
        QuickOp(boolean load) { this.load = load; }
        @Override public boolean active() {
            return !stopped && !cancelled && SystemClock.elapsedRealtime() < deadline;
        }
        void finishFrame(String value) { frameResult = value; handled.countDown(); }
    }

    public boolean hasQuickSave() { return !stopped && slot.present(); }
    public boolean supportsTimeline() { return !stopped && stateSupport == 1; }
    public int rewindSeconds() { return stopped ? 0 : secondsBack; }

    /**
     * Synchronous result for the LAN/dialog worker. No file or native calls execute on that thread.
     * Only one command may be in flight; a timed-out command cannot stay queued for later application.
     */
    public String quickAction(boolean load) {
        if (stopped) return "closed";
        if (stateSupport < 0) return "unsupported";
        if (stateSupport == 0 || Looper.myLooper() == Looper.getMainLooper() ||
                ((phone.get() | localKeys) & REWIND) != 0 ||
                !quickBusy.compareAndSet(false, true)) return "busy";
        final QuickOp op = new QuickOp(load);
        Thread io = new Thread(new Runnable() {
            @Override public void run() {
                try {
                    if (op.load) {
                        op.packet = slot.read(op);
                        if (op.packet == null) { op.result = "no_save"; return; }
                    }
                    if (!op.active() || !pending.compareAndSet(null, op)) return;
                    long wait = op.deadline - SystemClock.elapsedRealtime();
                    if (wait <= 0 || !op.handled.await(wait, TimeUnit.MILLISECONDS)) return;
                    op.result = op.frameResult;
                    if (!op.load && "captured".equals(op.frameResult)) {
                        op.result = "busy";
                        slot.write(op.packet, op);
                        op.result = "saved";
                    }
                } catch (IOException e) {
                    if (op.active()) {
                        Log.w(TAG, "Quick state file operation failed", e);
                        op.result = "failed";
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    pending.compareAndSet(op, null);
                    quickBusy.set(false);
                    op.done.countDown();
                }
            }
        }, "RetroLAN-QuickState");
        io.setDaemon(true);
        try {
            io.start();
        } catch (RuntimeException e) {
            quickBusy.set(false);
            return "failed";
        }
        try {
            long wait = op.deadline - SystemClock.elapsedRealtime();
            if (wait > 0 && op.done.await(wait, TimeUnit.MILLISECONDS)) {
                String outcome = op.result;
                return stopped && "busy".equals(outcome) ? "closed" : outcome;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        op.cancelled = true;
        pending.compareAndSet(op, null);
        return stopped ? "closed" : "busy";
    }

    /** Idempotent, invoked on Back (and onPause by the containing activity). */
    public void stop() {
        stopped = true;
        localKeys = 0;
        QuickOp abandoned = pending.getAndSet(null);
        if (abandoned != null) abandoned.finishFrame("closed");

        setKeepScreenOn(false);
        synchronized (display) {
            display.notifyAll();
            if (worker != null) LockSupport.unpark(worker);
        }
    }

    @Override protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    private static final int PCM_MAX_SAMPLES = 4096;

    private final class AudioOutput {
        private final int sourceRate;
        private final int[] rates = new int[4];
        private int rateCount, probe;
        private AudioTrack track;
        private PcmResampler resampler;
        private short[] output;
        private boolean mono;

        AudioOutput(int sourceRate) {
            this.sourceRate = sourceRate;
            int mixerRate = 0;
            try { mixerRate = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC); }
            catch (RuntimeException e) { Log.w(TAG, "Audio mixer rate query failed", e); }
            // Keep NES at its existing standard rate; prefer a common output for GBA (32768 Hz).
            if (sourceRate == 44100 || sourceRate == 48000) addRate(sourceRate);
            if (mixerRate == 44100 || mixerRate == 48000) addRate(mixerRate);
            addRate(48000);
            addRate(44100);
            addRate(sourceRate);
            addRate(mixerRate);
            Log.i(TAG, "Audio negotiate: core=" + sourceRate + "Hz mixer=" + mixerRate + "Hz");
        }

        private void addRate(int rate) {
            if (rate < 8000 || rate > 65535 || rateCount == rates.length) return;
            for (int i = 0; i < rateCount; ++i) if (rates[i] == rate) return;
            rates[rateCount++] = rate;
        }

        boolean openNext() {
            close();
            // Prefer stereo at any usable rate, then try mono on devices with a limited output path.
            while (probe < 2 * rateCount && !stopped) {
                int rate = rates[probe % rateCount];
                mono = probe++ >= rateCount;
                int channels = mono ? AudioFormat.CHANNEL_OUT_MONO : AudioFormat.CHANNEL_OUT_STEREO;
                int frameBytes = mono ? 2 : 4;
                String mode = rate + "Hz/" + (mono ? "mono" : "stereo");
                AudioTrack candidate = null;
                try {
                    int min = AudioTrack.getMinBufferSize(rate, channels, AudioFormat.ENCODING_PCM_16BIT);
                    if (min <= 0) {
                        Log.w(TAG, "Audio " + mode + " minimum buffer failed: " + min);
                        continue;
                    }
                    int frameCount = Math.max((min + frameBytes - 1) / frameBytes, rate / 20);
                    candidate = new AudioTrack(AudioManager.STREAM_MUSIC, rate, channels,
                            AudioFormat.ENCODING_PCM_16BIT, frameCount * frameBytes, AudioTrack.MODE_STREAM);
                    if (candidate.getState() != AudioTrack.STATE_INITIALIZED) {
                        Log.w(TAG, "Audio " + mode + " not initialized; min=" + min);
                        continue;
                    }
                    candidate.play();
                    if (candidate.getPlayState() != AudioTrack.PLAYSTATE_PLAYING) {
                        Log.w(TAG, "Audio " + mode + " did not start");
                        continue;
                    }
                    resampler = sourceRate == rate ? null : new PcmResampler(sourceRate, rate);
                    output = (resampler != null || mono)
                            ? new short[resampler == null ? PCM_MAX_SAMPLES : resampler.maxSamples(PCM_MAX_SAMPLES)]
                            : null;
                    track = candidate;
                    Log.i(TAG, "Audio ready: " + sourceRate + "Hz -> " + mode + "; buffer=" + frameCount + " frames");
                    return true;
                } catch (RuntimeException e) {
                    Log.w(TAG, "Audio " + mode + " open failed", e);
                } finally {
                    if (candidate != track) release(candidate);
                }
            }
            if (!stopped) Log.w(TAG, "Audio disabled: no usable output format");
            return false;
        }

        boolean write(short[] pcm, int samples) {
            try {
                short[] data = pcm;
                if (resampler != null) {
                    samples = resampler.convert(pcm, samples, output);
                    data = output;
                }
                if (mono) {
                    for (int i = 0; i < samples; i += 2)
                        output[i/2] = (short)((data[i] + data[i+1]) / 2);
                    data = output;
                    samples /= 2;
                }
                for (int off = 0; off < samples && !stopped; ) {
                    int n = track.write(data, off, samples - off);
                    if (n <= 0) throw new IllegalStateException("AudioTrack.write returned " + n);
                    off += n;
                }
                return true;
            } catch (RuntimeException e) {
                Log.w(TAG, "Audio write failed; trying alternate output format", e);
                // Don't replay a partial buffer on the new device. Resume with the next frame.
                return openNext();
            }
        }

        void freeze() {
            if (track == null) return;
            try {
                track.pause();
                track.flush();
                if (resampler != null) resampler.reset();
            } catch (RuntimeException e) {
                Log.w(TAG, "Audio flush failed", e);
                close();
            }
        }

        boolean resume() {
            if (track == null) return openNext();
            try { track.play(); return true; }
            catch (RuntimeException e) {
                Log.w(TAG, "Audio resume failed", e);
                return openNext();
            }
        }

        void close() {
            release(track);
            track = null;
            resampler = null;
            output = null;
        }
    }

    private static void release(AudioTrack t) {
        if (t == null) return;
        try { t.pause(); t.flush(); } catch (RuntimeException ignored) { }
        try { t.release(); } catch (RuntimeException ignored) { }
    }

    private void play() {
        boolean opened = false;
        AudioOutput audio = null;
        try {
            System.loadLibrary("retrolan");
            if (!saves.isDirectory() && !saves.mkdirs()) {
                notifyUi(Text.SAVE_DIR, true);
                return;
            }
            if (gba && (gbaLibrary == null || !gbaLibrary.isFile())) {
                notifyUi(Text.NO_GBA_CORE, true);
                return;
            }
            File save = new File(saves, game.getName() + ".srm");
            int rate = nativeOpen(game.getAbsolutePath(), save.getAbsolutePath(),
                    gbaLibrary == null ? null : gbaLibrary.getAbsolutePath());
            if (rate == 0) {
                notifyUi(gba ? Text.RUN_GBA_FAIL
                              : Text.RUN_NES_FAIL, true);
                return;
            }
            opened = true;
            audio = new AudioOutput(rate);
            if (!audio.openNext()) {
                audio = null;
                if (!stopped) notifyUi(Text.AUDIO_START, false);
            }
            short[] pcm = new short[PCM_MAX_SAMPLES];
            long period = nativePeriod();
            long deadline = System.nanoTime();
            long gameTime = 0, lastCapture = -TimelineBuffer.INTERVAL_NS, nextRewind = 0;
            TimelineBuffer timeline = new TimelineBuffer();
            boolean rewinding = false;
            int bound = -1;
            int frames = 0, muteFrames = 0;
            boolean warned = false;
            try { Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY); }
            catch (SecurityException ignored) { }
            while (!stopped) {
                synchronized (display) {
                    while (surface == null && !stopped) display.wait();
                    if (stopped) break;
                    if (bound != generation) {
                        if (!nativeSurface(surface)) {
                            notifyUi(Text.SURFACE_FAIL, true);
                            return;
                        }
                        bound = generation;
                        deadline = System.nanoTime();
                    }
                }
                int keys = phone.get() | localKeys;
                boolean hold = stateSupport == 1 && (keys & REWIND) != 0;
                if (hold && !rewinding) {
                    rewinding = true;
                    nextRewind = 0;
                    if (audio != null) audio.freeze();
                } else if (!hold && rewinding) {
                    rewinding = false;
                    muteFrames = 2;
                    if (audio != null && !audio.resume()) audio = null;
                    // Build a fresh branch from this time, not from the discarded future.
                    lastCapture = gameTime - TimelineBuffer.INTERVAL_NS;
                }

                boolean showRestored = false;
                QuickOp op = pending.getAndSet(null);
                if (op != null) {
                    String result;
                    if (stopped) result = "closed";
                    else if (!op.active() || rewinding) result = "busy";
                    else if (stateSupport != 1) result = "unsupported";
                    else if (op.load) {
                        if (nativeRestore(op.packet)) {
                            if (audio != null) { audio.freeze(); if (!audio.resume()) audio = null; }
                            muteFrames = 2;
                            timeline.clear();
                            lastCapture = gameTime - TimelineBuffer.INTERVAL_NS;
                            showRestored = true;
                            result = "loaded";
                        } else result = "failed";
                    } else {
                        op.packet = nativeCapture();
                        result = op.packet == null ? "failed" : "captured";
                    }
                    op.finishFrame(result);
                }

                if (rewinding) {
                    long now = System.nanoTime();
                    if (now >= nextRewind) {
                        TimelineBuffer.Entry earlier = timeline.previous(gameTime);
                        if (earlier != null && nativeRestore(earlier.data)) {
                            gameTime = earlier.gameTime;
                            showRestored = true;
                        }
                        // Preview one 200 ms historical step per ~100 ms without catch-up bursts.
                        nextRewind = now + TimelineBuffer.INTERVAL_NS / 2;
                    }
                }

                int samples = 0;
                boolean stepped = false;
                synchronized (display) {
                    if (surface != null && bound == generation && !stopped) {
                        if (showRestored) {
                            if (!nativePresent()) samples = -2;
                        } else if (!rewinding) {
                            samples = nativeStep(keys & ~REWIND, audio == null || muteFrames > 0 ? null : pcm);
                            stepped = true;
                        }
                    }
                }
                if (samples < 0) {
                    notifyUi(samples == -2 ? Text.VIDEO_FAIL : Text.EMU_STOP, true);
                    break;
                }
                if (stepped) {
                    gameTime += period;
                    if (stateSupport == 0) stateSupport = nativeStateSupported() ? 1 : -1;
                    if (stateSupport == 1 && gameTime - lastCapture >= TimelineBuffer.INTERVAL_NS - period / 2) {
                        timeline.add(gameTime, nativeCapture());
                        lastCapture = gameTime;
                    }
                    if (muteFrames > 0) muteFrames--;  // Drain residual core PCM silently after a discontinuity.
                    else if (audio != null && samples > 0 && !audio.write(pcm, samples)) {
                        audio = null;
                        if (!stopped) notifyUi(Text.AUDIO_INTERRUPTED, false);
                    }
                    if (++frames == 1800) {
                        frames = 0;
                        if (!nativeSave() && !warned) {
                            warned = true;
                            notifyUi(Text.SAVE_FAIL, false);
                        }
                    }
                }
                timeline.expire(gameTime);
                secondsBack = timeline.seconds(gameTime);
                deadline += period;
                long left = deadline - System.nanoTime();
                if (left > 0) LockSupport.parkNanos(left);
                else if (left < -period) deadline = System.nanoTime();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (LinkageError e) {
            Log.e(TAG, "Native library error", e);
            notifyUi(Text.LOAD_CORE_FAIL, true);
        } catch (RuntimeException e) {
            Log.e(TAG, "Game error", e);
            notifyUi(Text.RUN_GAME_FAIL, true);
        } finally {
            stateSupport = -1;
            secondsBack = 0;
            QuickOp abandoned = pending.getAndSet(null);
            if (abandoned != null) abandoned.finishFrame("closed");
            if (audio != null) audio.close();
            if (opened && !nativeClose()) notifyUi(Text.SAVE_FAIL, false);
        }
    }

    private void notifyUi(final Text text, final boolean exit) {
        ui.post(new Runnable() {
            @Override public void run() {
                if (stopped && exit) return;
                Toast.makeText(getContext().getApplicationContext(), LanguagePreference.current(getContext()).t(text), Toast.LENGTH_LONG).show();
                if (exit && onExit != null) onExit.run();
            }
        });
    }

    private static File gbaLibrary(Context context) {
        String dir = context.getApplicationInfo().nativeLibraryDir;
        return dir == null ? null : new File(dir, "libretrolan_mgba.so");
    }

    static boolean gbaAvailable(Context context) {
        File library = gbaLibrary(context);
        return library != null && library.isFile();
    }

    private static native int nativeOpen(String game, String save, String gbaLibrary);
    private static native long nativePeriod();
    private static native boolean nativeSurface(Surface surface);
    private static native int nativeStep(int buttons, short[] pcm);
    private static native boolean nativeStateSupported();
    private static native byte[] nativeCapture();
    private static native boolean nativeRestore(byte[] data);
    private static native boolean nativePresent();
    private static native boolean nativeSave();
    private static native boolean nativeClose();
}
