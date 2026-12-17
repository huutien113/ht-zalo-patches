package io.github.huutien113.extension.zalo.media;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class AudioTrimmer
{
    private AudioTrimmer()
    {
    }

    public static boolean trimToWav(File sourceFile, File destFile, long startMs, long endMs)
    {
        if (sourceFile == null || destFile == null || sourceFile.isFile() == false)
        {
            return false;
        }
        if (endMs <= startMs)
        {
            return false;
        }
        MediaExtractor extractor = null;
        MediaCodec codec = null;
        FileOutputStream fos = null;
        try
        {
            extractor = new MediaExtractor();
            extractor.setDataSource(sourceFile.getAbsolutePath());
            int audioTrackIndex = -1;
            MediaFormat audioFormat = null;
            int trackCount = extractor.getTrackCount();
            for (int i = 0; i < trackCount; i = i + 1)
            {
                MediaFormat format = extractor.getTrackFormat(i);
                String mime = format.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/") == true)
                {
                    audioTrackIndex = i;
                    audioFormat = format;
                    break;
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null)
            {
                return false;
            }
            String mime = audioFormat.getString(MediaFormat.KEY_MIME);
            if (mime == null)
            {
                return false;
            }
            int sampleRate = 44100;
            if (audioFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE) == true)
            {
                sampleRate = audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            }
            int channelCount = 2;
            if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT) == true)
            {
                channelCount = audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            }

            extractor.selectTrack(audioTrackIndex);
            long startUs = startMs * 1000L;
            long endUs = endMs * 1000L;
            if (startUs > 0L)
            {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            }

            codec = MediaCodec.createDecoderByType(mime);
            codec.configure(audioFormat, null, null, 0);
            codec.start();

            File parent = destFile.getParentFile();
            if (parent != null && parent.exists() == false)
            {
                parent.mkdirs();
            }
            fos = new FileOutputStream(destFile);
            byte[] emptyHeader = new byte[44];
            fos.write(emptyHeader);

            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false;
            boolean outputDone = false;
            long totalAudioBytes = 0L;

            while (outputDone == false)
            {
                if (inputDone == false)
                {
                    int inIndex = codec.dequeueInputBuffer(10000L);
                    if (inIndex >= 0)
                    {
                        ByteBuffer inputBuffer = codec.getInputBuffer(inIndex);
                        if (inputBuffer != null)
                        {
                            int sampleSize = extractor.readSampleData(inputBuffer, 0);
                            if (sampleSize < 0)
                            {
                                codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                inputDone = true;
                            }
                            else
                            {
                                long sampleTimeUs = extractor.getSampleTime();
                                if (sampleTimeUs > endUs + 500000L)
                                {
                                    codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                    inputDone = true;
                                }
                                else
                                {
                                    codec.queueInputBuffer(inIndex, 0, sampleSize, sampleTimeUs, 0);
                                    extractor.advance();
                                }
                            }
                        }
                    }
                }

                int outIndex = codec.dequeueOutputBuffer(info, 10000L);
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED)
                {
                    MediaFormat outFormat = codec.getOutputFormat();
                    if (outFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE) == true)
                    {
                        sampleRate = outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    }
                    if (outFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT) == true)
                    {
                        channelCount = outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    }
                }
                else if (outIndex >= 0)
                {
                    ByteBuffer outBuffer = codec.getOutputBuffer(outIndex);
                    if (outBuffer != null && info.size > 0)
                    {
                        long ptsUs = info.presentationTimeUs;
                        int bytesPerSample = 2 * channelCount;
                        long frameDurationUs = 0L;
                        if (sampleRate > 0 && bytesPerSample > 0)
                        {
                            long frameCount = info.size / bytesPerSample;
                            frameDurationUs = (frameCount * 1000000L) / sampleRate;
                        }
                        long bufferEndUs = ptsUs + frameDurationUs;

                        if (bufferEndUs >= startUs && ptsUs <= endUs)
                        {
                            byte[] raw = new byte[info.size];
                            outBuffer.position(info.offset);
                            outBuffer.limit(info.offset + info.size);
                            outBuffer.get(raw);

                            int sliceStart = 0;
                            int sliceEnd = raw.length;
                            if (ptsUs < startUs && sampleRate > 0 && bytesPerSample > 0)
                            {
                                long skipUs = startUs - ptsUs;
                                int skipFrames = (int) ((skipUs * sampleRate) / 1000000L);
                                int skipBytes = skipFrames * bytesPerSample;
                                if (skipBytes > sliceStart)
                                {
                                    sliceStart = skipBytes;
                                }
                            }
                            if (bufferEndUs > endUs && sampleRate > 0 && bytesPerSample > 0)
                            {
                                long keepUs = endUs - ptsUs;
                                int keepFrames = (int) ((keepUs * sampleRate) / 1000000L);
                                int keepBytes = keepFrames * bytesPerSample;
                                if (keepBytes < sliceEnd)
                                {
                                    sliceEnd = keepBytes;
                                }
                            }
                            if (sliceStart < 0)
                            {
                                sliceStart = 0;
                            }
                            if (sliceEnd > raw.length)
                            {
                                sliceEnd = raw.length;
                            }
                            if (sliceEnd > sliceStart)
                            {
                                int len = sliceEnd - sliceStart;
                                fos.write(raw, sliceStart, len);
                                totalAudioBytes = totalAudioBytes + len;
                            }
                        }
                        if (ptsUs > endUs)
                        {
                            outputDone = true;
                        }
                    }
                    codec.releaseOutputBuffer(outIndex, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0)
                    {
                        outputDone = true;
                    }
                }
            }

            fos.flush();
            fos.close();
            fos = null;

            if (totalAudioBytes <= 0L)
            {
                destFile.delete();
                return false;
            }
            writeWavHeader(destFile, totalAudioBytes, sampleRate, channelCount, 16);
            return true;
        }
        catch (Throwable ignored)
        {
            if (destFile.exists() == true)
            {
                destFile.delete();
            }
            return false;
        }
        finally
        {
            if (fos != null)
            {
                try
                {
                    fos.close();
                }
                catch (Throwable ignored)
                {
                }
            }
            if (codec != null)
            {
                try
                {
                    codec.stop();
                }
                catch (Throwable ignored)
                {
                }
                try
                {
                    codec.release();
                }
                catch (Throwable ignored)
                {
                }
            }
            if (extractor != null)
            {
                try
                {
                    extractor.release();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
    }

    private static void writeWavHeader(File file, long totalAudioLen, int sampleRate, int channels, int bitsPerSample) throws Exception
    {
        long totalDataLen = totalAudioLen + 36L;
        long byteRate = (long) sampleRate * (long) channels * (long) bitsPerSample / 8L;
        int blockAlign = channels * bitsPerSample / 8;

        ByteBuffer header = ByteBuffer.allocate(44);
        header.order(ByteOrder.LITTLE_ENDIAN);
        header.put((byte) 'R');
        header.put((byte) 'I');
        header.put((byte) 'F');
        header.put((byte) 'F');
        header.putInt((int) totalDataLen);
        header.put((byte) 'W');
        header.put((byte) 'A');
        header.put((byte) 'V');
        header.put((byte) 'E');
        header.put((byte) 'f');
        header.put((byte) 'm');
        header.put((byte) 't');
        header.put((byte) ' ');
        header.putInt(16);
        header.putShort((short) 1);
        header.putShort((short) channels);
        header.putInt(sampleRate);
        header.putInt((int) byteRate);
        header.putShort((short) blockAlign);
        header.putShort((short) bitsPerSample);
        header.put((byte) 'd');
        header.put((byte) 'a');
        header.put((byte) 't');
        header.put((byte) 'a');
        header.putInt((int) totalAudioLen);

        RandomAccessFile raf = new RandomAccessFile(file, "rw");
        try
        {
            raf.seek(0L);
            raf.write(header.array());
        }
        finally
        {
            raf.close();
        }
    }
}
