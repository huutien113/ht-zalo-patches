package io.github.huutien113.extension.zalo.media;

final class GroupAudioMixer {
    static final int MAX_MIC_MS = 200;
    static final int MAX_MIC_BACKLOG_MS = 60;

    private final int outRate;
    private final short[] mic;
    private int micStart;
    private int micCount;
    private final int maxBacklog;
    private short[] scratch = new short[0];
    private byte[] out = new byte[0];
    private long micDropped;

    GroupAudioMixer(int outRate) {
        if (outRate < 8000 || outRate > 192000) {
            throw new IllegalArgumentException("rate " + outRate);
        }
        this.outRate = outRate;
        int micSize = outRate * MAX_MIC_MS / 1000;
        if (micSize < 1) {
            micSize = 1;
        }
        this.mic = new short[micSize];
        this.maxBacklog = outRate * MAX_MIC_BACKLOG_MS / 1000;
    }

    int outRate() {
        return outRate;
    }

    long micDropped() {
        return micDropped;
    }

    void clearMic() {
        micStart = 0;
        micCount = 0;
    }

    void pushMic(byte[] pcm, int length, int rate, int channels) {
        int count = toMono(pcm, length, rate, channels);
        int from = 0;
        if (count > mic.length) {
            micDropped = micDropped + (count - mic.length);
            from = count - mic.length;
            count = mic.length;
        }
        int overflow = micCount + count - mic.length;
        if (overflow > 0) {
            dropMic(overflow);
        }
        int end = (micStart + micCount) % mic.length;
        for (int index = 0; index < count; index = index + 1) {
            mic[end] = scratch[from + index];
            end = end + 1;
            if (end == mic.length) {
                end = 0;
            }
        }
        micCount = micCount + count;
    }

    int mixPlayout(byte[] pcm, int length, int rate, int channels) {
        int count = toMono(pcm, length, rate, channels);
        if (out.length < count * 2) {
            out = new byte[count * 2];
        }
        for (int index = 0; index < count; index = index + 1) {
            int sample = scratch[index];
            if (micCount > 0) {
                sample = sample + mic[micStart];
                micStart = micStart + 1;
                if (micStart == mic.length) {
                    micStart = 0;
                }
                micCount = micCount - 1;
            }
            if (sample > Short.MAX_VALUE) {
                sample = Short.MAX_VALUE;
            } else if (sample < Short.MIN_VALUE) {
                sample = Short.MIN_VALUE;
            }
            out[index * 2] = (byte) sample;
            out[index * 2 + 1] = (byte) (sample >> 8);
        }
        if (micCount > maxBacklog) {
            dropMic(micCount - maxBacklog);
        }
        return count * 2;
    }

    byte[] output() {
        return out;
    }

    private void dropMic(int samples) {
        int drop = Math.min(samples, micCount);
        micStart = (micStart + drop) % mic.length;
        micCount = micCount - drop;
        micDropped = micDropped + drop;
    }

    private int toMono(byte[] pcm, int length, int rate, int channels) {
        if (pcm == null || length <= 0) {
            return 0;
        }
        int channelCount = 1;
        if (channels == 2) {
            channelCount = 2;
        }
        int usableLength = Math.min(length, pcm.length);
        int frames = usableLength / (2 * channelCount);
        if (frames == 0) {
            return 0;
        }
        boolean resample = false;
        if (rate > 0 && rate != outRate) {
            resample = true;
        }
        short[] mono = null;
        short[] target;
        if (resample == true) {
            mono = new short[frames];
            target = mono;
        } else {
            target = ensureScratch(frames);
        }
        for (int frame = 0; frame < frames; frame = frame + 1) {
            int offset = frame * 2 * channelCount;
            int low = pcm[offset] & 0xFF;
            int high = pcm[offset + 1] << 8;
            int value = (short) (low | high);
            if (channelCount == 2) {
                int low2 = pcm[offset + 2] & 0xFF;
                int high2 = pcm[offset + 3] << 8;
                int value2 = (short) (low2 | high2);
                value = (value + value2) / 2;
            }
            target[frame] = (short) value;
        }
        if (resample == false) {
            return frames;
        }
        int count = (int) ((long) frames * outRate / rate);
        if (count <= 0) {
            return 0;
        }
        short[] into = ensureScratch(count);
        double step = (double) rate / outRate;
        for (int index = 0; index < count; index = index + 1) {
            double position = index * step;
            int left = (int) position;
            int right = Math.min(left + 1, frames - 1);
            double fraction = position - left;
            double interpolated = mono[left] + (mono[right] - mono[left]) * fraction;
            into[index] = (short) Math.round(interpolated);
        }
        return count;
    }

    private short[] ensureScratch(int count) {
        if (scratch.length < count) {
            scratch = new short[count];
        }
        return scratch;
    }

    static byte[] wavHeader(int rate, long dataBytes) {
        long data = Math.min(dataBytes, 0xFFFFFFFFL - 36);
        byte[] header = new byte[44];
        ascii(header, 0, "RIFF");
        le32(header, 4, data + 36);
        ascii(header, 8, "WAVE");
        ascii(header, 12, "fmt ");
        le32(header, 16, 16);
        le16(header, 20, 1);
        le16(header, 22, 1);
        le32(header, 24, rate);
        le32(header, 28, rate * 2L);
        le16(header, 32, 2);
        le16(header, 34, 16);
        ascii(header, 36, "data");
        le32(header, 40, data);
        return header;
    }

    private static void ascii(byte[] into, int offset, String text) {
        for (int index = 0; index < text.length(); index = index + 1) {
            into[offset + index] = (byte) text.charAt(index);
        }
    }

    private static void le16(byte[] into, int offset, int value) {
        into[offset] = (byte) value;
        into[offset + 1] = (byte) (value >> 8);
    }

    private static void le32(byte[] into, int offset, long value) {
        le16(into, offset, (int) value);
        le16(into, offset + 2, (int) (value >> 16));
    }
}
