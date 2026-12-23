package io.github.huutien113.extension.zalo.media;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;

import io.github.huutien113.extension.zalo.ZaloConfig;
import io.github.huutien113.extension.zalo.ZaloSignatureBypass;

public final class GroupCallRecorder {
    private static final String TAG = "HTZaloGroupCallRec";
    private static final String CONFIG_KEY = "enable_group_call_recording";
    private static final String OUTPUT_FOLDER = "HTZaloPatches";

    private static final String GROUP_FLAG_CLASS = "f9t";
    private static final String GROUP_FLAG = "B";
    private static final int DEFAULT_RATE = 48000;
    private static final int MAX_PENDING_CHUNKS = 500;
    private static final long AUTO_START_DELAY_MS = 300;
    private static final long MIN_DATA_BYTES = 16000;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static volatile int playoutRate = DEFAULT_RATE;
    private static volatile int playoutChannels = 1;
    private static volatile int recordRate = DEFAULT_RATE;
    private static volatile int recordChannels = 1;

    private static volatile Session session;
    private static volatile Field groupFlagField;
    private static boolean autoHandled;

    private static final Runnable AUTO_START = new Runnable() {
        @Override
        public void run() {
            maybeAutoStart();
        }
    };

    private GroupCallRecorder() {
    }

    public static boolean forceJavaAudio(boolean groupCall) {
        if (groupCall == false) {
            return false;
        }
        try {
            return ZaloConfig.getBoolean(CONFIG_KEY, false);
        } catch (Throwable failure) {
            Log.e(TAG, "forceJavaAudio check failed", failure);
            return false;
        }
    }

    public static void onPlayoutInit(int sampleRate, int channels) {
        if (sampleRate >= 8000) {
            playoutRate = sampleRate;
        }
        if (channels >= 1) {
            playoutChannels = channels;
        }
        if (session != null) {
            Log.i(TAG, "playout init " + sampleRate + "Hz " + channels + "ch");
        }
    }

    public static void onRecordInit(int sampleRate, int channels) {
        if (sampleRate >= 8000) {
            recordRate = sampleRate;
        }
        if (channels >= 1) {
            recordChannels = channels;
        }
        if (session != null) {
            Log.i(TAG, "record init " + sampleRate + "Hz " + channels + "ch");
        }
    }

    public static void onPlayoutStop() {
        Session current = session;
        if (current != null) {
            current.offerMarker(Chunk.PLAYOUT_STOP);
        }
    }

    public static void onRecordStop() {
        Session current = session;
        if (current != null) {
            current.offerMarker(Chunk.MIC_STOP);
        }
    }

    public static void onPlayout(ByteBuffer buffer, int bytes) {
        Session current = session;
        if (current == null) {
            return;
        }
        current.offer(Chunk.PLAYOUT, buffer, bytes, playoutRate, playoutChannels);
    }

    public static void onRecorded(ByteBuffer buffer, int bytes) {
        Session current = session;
        if (current == null) {
            return;
        }
        current.offer(Chunk.MIC, buffer, bytes, recordRate, recordChannels);
    }

    public static void onGroupConnected() {
        try {
            MAIN.removeCallbacks(AUTO_START);
            MAIN.postDelayed(AUTO_START, AUTO_START_DELAY_MS);
        } catch (Throwable failure) {
            Log.e(TAG, "onGroupConnected failed", failure);
        }
    }

    public static void onGroupCallEnd() {
        try {
            stop();
            resetAuto();
        } catch (Throwable failure) {
            Log.e(TAG, "onGroupCallEnd failed", failure);
        }
    }

    private static synchronized void resetAuto() {
        autoHandled = false;
        MAIN.removeCallbacks(AUTO_START);
    }

    private static void maybeAutoStart() {
        try {
            if (ZaloConfig.getBoolean(CONFIG_KEY, false) == false) {
                return;
            }
            if (isGroupFlag() == false) {
                return;
            }
            Context context = ZaloSignatureBypass.getAppContext();
            if (context == null) {
                return;
            }
            synchronized (GroupCallRecorder.class) {
                if (autoHandled == true || session != null) {
                    return;
                }
                autoHandled = true;
            }
            start(context);
        } catch (Throwable failure) {
            Log.e(TAG, "maybeAutoStart failed", failure);
        }
    }

    public static boolean isRecording() {
        return session != null;
    }

    public static synchronized void start(Context context) {
        if (session != null) {
            return;
        }
        try {
            Context app = context.getApplicationContext();
            if (app == null) {
                app = context;
            }
            File wavFile = createOutputFile(app);
            Session started = new Session(wavFile, playoutRate);
            started.begin();
            session = started;
            Log.i(TAG, "started group call recording: " + wavFile.getAbsolutePath());
        } catch (Throwable failure) {
            Log.e(TAG, "start failed", failure);
        }
    }

    public static void stop() {
        Session stopped;
        synchronized (GroupCallRecorder.class) {
            stopped = session;
            if (stopped == null) {
                return;
            }
            session = null;
        }
        stopped.requestFinish();
    }

    private static File createOutputFile(Context app) {
        File dir = new File(app.getFilesDir(), OUTPUT_FOLDER);
        if (dir.exists() == false) {
            dir.mkdirs();
        }
        SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US);
        String stamp = sdf.format(new Date());
        File file = new File(dir, "group_" + stamp + ".wav");
        int suffix = 2;
        while (file.exists() == true) {
            file = new File(dir, "group_" + stamp + "_" + suffix + ".wav");
            suffix = suffix + 1;
        }
        return file;
    }

    static boolean isGroupFlag() {
        try {
            Field field = groupFlagField;
            if (field == null) {
                Class<?> cls = Class.forName(GROUP_FLAG_CLASS);
                field = cls.getField(GROUP_FLAG);
                groupFlagField = field;
            }
            return field.getBoolean(null);
        } catch (Throwable failure) {
            return false;
        }
    }

    private static final class Chunk {
        static final int PLAYOUT = 0;
        static final int MIC = 1;
        static final int PLAYOUT_STOP = 2;
        static final int MIC_STOP = 3;

        final int kind;
        final byte[] data;
        final int rate;
        final int channels;

        Chunk(int kind, byte[] data, int rate, int channels) {
            this.kind = kind;
            this.data = data;
            this.rate = rate;
            this.channels = channels;
        }
    }

    private static final class Session implements Runnable {
        final File file;
        final GroupAudioMixer mixer;
        private final ConcurrentLinkedQueue<Chunk> queue = new ConcurrentLinkedQueue<Chunk>();
        private final AtomicInteger pending = new AtomicInteger();
        private final AtomicInteger dropped = new AtomicInteger();
        private volatile Thread writer;
        private volatile boolean finishing;

        Session(File file, int rate) {
            this.file = file;
            int validRate = DEFAULT_RATE;
            if (rate >= 8000 && rate <= 192000) {
                validRate = rate;
            }
            this.mixer = new GroupAudioMixer(validRate);
        }

        void begin() throws IOException {
            FileOutputStream out = new FileOutputStream(file);
            try {
                out.write(GroupAudioMixer.wavHeader(mixer.outRate(), 0));
            } finally {
                out.close();
            }
            Thread thread = new Thread(this, "HTZaloGroupCallRec");
            writer = thread;
            thread.start();
        }

        void offer(int kind, ByteBuffer buffer, int bytes, int rate, int channels) {
            try {
                if (buffer == null || bytes <= 0 || finishing == true) {
                    return;
                }
                if (pending.get() >= MAX_PENDING_CHUNKS) {
                    dropped.incrementAndGet();
                    return;
                }
                int length = Math.min(bytes, buffer.capacity());
                byte[] copy = new byte[length];
                ByteBuffer view = buffer.duplicate();
                view.clear();
                view.get(copy, 0, length);
                queue.offer(new Chunk(kind, copy, rate, channels));
                pending.incrementAndGet();
                Thread thread = writer;
                if (thread != null) {
                    LockSupport.unpark(thread);
                }
            } catch (Throwable failure) {
                Log.e(TAG, "offer failed", failure);
            }
        }

        void offerMarker(int kind) {
            try {
                if (finishing == true) {
                    return;
                }
                queue.offer(new Chunk(kind, null, 0, 0));
                pending.incrementAndGet();
            } catch (Throwable failure) {
                Log.e(TAG, "offerMarker failed", failure);
            }
        }

        void requestFinish() {
            finishing = true;
            Thread thread = writer;
            if (thread != null) {
                LockSupport.unpark(thread);
            }
        }

        @Override
        public void run() {
            long dataBytes = 0;
            long playoutChunks = 0;
            long micChunks = 0;
            OutputStream out = null;
            try {
                out = new BufferedOutputStream(new FileOutputStream(file, true), 64 * 1024);
                while (true) {
                    Chunk chunk = queue.poll();
                    if (chunk == null) {
                        if (finishing == true && queue.isEmpty() == true) {
                            break;
                        }
                        LockSupport.parkNanos(20_000_000L);
                        continue;
                    }
                    pending.decrementAndGet();
                    if (chunk.kind == Chunk.PLAYOUT) {
                        int length = mixer.mixPlayout(chunk.data, chunk.data.length, chunk.rate, chunk.channels);
                        out.write(mixer.output(), 0, length);
                        dataBytes = dataBytes + length;
                        playoutChunks = playoutChunks + 1;
                    } else if (chunk.kind == Chunk.MIC) {
                        mixer.pushMic(chunk.data, chunk.data.length, chunk.rate, chunk.channels);
                        micChunks = micChunks + 1;
                    } else if (chunk.kind == Chunk.MIC_STOP) {
                        mixer.clearMic();
                    }
                }
            } catch (Throwable failure) {
                Log.e(TAG, "writing wav failed", failure);
            } finally {
                if (out != null) {
                    try {
                        out.close();
                    } catch (IOException ignored) {
                    }
                }
            }
            if (dataBytes < MIN_DATA_BYTES) {
                file.delete();
                Log.w(TAG, "recording too short, deleted: " + dataBytes + " bytes");
                return;
            }
            RandomAccessFile wav = null;
            try {
                wav = new RandomAccessFile(file, "rw");
                wav.seek(0);
                wav.write(GroupAudioMixer.wavHeader(mixer.outRate(), dataBytes));
            } catch (Throwable failure) {
                Log.e(TAG, "updating wav header failed", failure);
            } finally {
                if (wav != null) {
                    try {
                        wav.close();
                    } catch (IOException ignored) {
                    }
                }
            }
            Log.i(TAG, "saved " + file.getAbsolutePath() + " (" + dataBytes + " bytes, " + playoutChunks + " playout, " + micChunks + " mic, " + dropped.get() + " dropped)");
        }
    }
}
