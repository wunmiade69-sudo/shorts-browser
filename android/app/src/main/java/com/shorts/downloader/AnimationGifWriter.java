package com.shorts.downloader;

import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.OutputStream;
import java.io.FileOutputStream;
import java.io.File;
import java.util.HashMap;
import java.util.Map;

/**
 * Small dependency-free GIF89a writer using a fixed RGB332 palette and GIF LZW.
 * Frames are written incrementally so export does not retain the whole animation in RAM.
 */
public final class AnimationGifWriter implements Closeable {
    private final OutputStream out;
    private final int width;
    private final int height;
    private final int delayCentiseconds;
    private boolean closed;
    private int frameCount;

    public AnimationGifWriter(File file, int width, int height, int fps) throws IOException {
        if (file == null) throw new IllegalArgumentException("Output file is required");
        if (width < 1 || height < 1 || width > 65535 || height > 65535) {
            throw new IllegalArgumentException("GIF dimensions are outside the supported range");
        }
        this.width = width;
        this.height = height;
        this.delayCentiseconds = Math.max(2, Math.min(65535, Math.round(100f / Math.max(1, Math.min(50, fps)))));
        this.out = new BufferedOutputStream(new FileOutputStream(file), 64 * 1024);
        writeHeader();
    }

    public void addFrame(int[] argbPixels) throws IOException {
        if (closed) throw new IOException("GIF writer is closed");
        if (argbPixels == null || argbPixels.length != width * height) {
            throw new IllegalArgumentException("Frame pixel count does not match GIF dimensions");
        }
        // Graphic Control Extension: disposal=1, no transparency, frame delay in centiseconds.
        out.write(0x21); out.write(0xF9); out.write(4); out.write(0x04);
        writeShort(delayCentiseconds);
        out.write(0); out.write(0);
        // Image descriptor and full-frame image data.
        out.write(0x2C);
        writeShort(0); writeShort(0); writeShort(width); writeShort(height);
        out.write(0); // global colour table is reused
        out.write(8); // minimum LZW code size for 256 palette entries
        SubBlockWriter blocks = new SubBlockWriter(out);
        LzwBitWriter bits = new LzwBitWriter(blocks);
        encodeLzw(argbPixels, bits);
        bits.flush();
        blocks.finish();
        frameCount++;
    }

    public int getFrameCount() { return frameCount; }

    private void writeHeader() throws IOException {
        out.write(new byte[]{'G','I','F','8','9','a'});
        writeShort(width); writeShort(height);
        out.write(0xF7); // global colour table, 8-bit colour resolution, 256 entries
        out.write(0); // background colour index
        out.write(0); // pixel aspect ratio
        for (int i = 0; i < 256; i++) {
            int r = ((i >>> 5) & 7) * 255 / 7;
            int g = ((i >>> 2) & 7) * 255 / 7;
            int b = (i & 3) * 255 / 3;
            out.write(r); out.write(g); out.write(b);
        }
        // Netscape application extension: loop forever.
        out.write(0x21); out.write(0xFF); out.write(11);
        out.write(new byte[]{'N','E','T','S','C','A','P','E','2','.','0'});
        out.write(3); out.write(1); writeShort(0); out.write(0);
    }

    private void encodeLzw(int[] pixels, LzwBitWriter bits) throws IOException {
        final int clearCode = 256;
        final int endCode = 257;
        final Map<Integer, Integer> dictionary = new HashMap<>(4096);
        int codeSize = 9;
        int nextCode = 258;
        bits.write(clearCode, codeSize);
        if (pixels.length == 0) {
            bits.write(endCode, codeSize);
            return;
        }
        int prefix = paletteIndex(pixels[0]);
        for (int i = 1; i < pixels.length; i++) {
            int symbol = paletteIndex(pixels[i]);
            int key = (prefix << 8) | symbol;
            Integer combined = dictionary.get(key);
            if (combined != null) {
                prefix = combined;
                continue;
            }
            bits.write(prefix, codeSize);
            if (nextCode < 4096) {
                dictionary.put(key, nextCode++);
                // The encoder dictionary is one code ahead of the decoder dictionary.
                if (nextCode > (1 << codeSize) && codeSize < 12) codeSize++;
            } else {
                bits.write(clearCode, codeSize);
                dictionary.clear();
                codeSize = 9;
                nextCode = 258;
            }
            prefix = symbol;
        }
        bits.write(prefix, codeSize);
        bits.write(endCode, codeSize);
    }

    private static int paletteIndex(int argb) {
        return (((argb >>> 16) & 0xFF) >>> 5) << 5
                | (((argb >>> 8) & 0xFF) >>> 5) << 2
                | ((argb & 0xFF) >>> 6);
    }

    private void writeShort(int value) throws IOException {
        out.write(value & 0xFF);
        out.write((value >>> 8) & 0xFF);
    }

    @Override public void close() throws IOException {
        if (closed) return;
        closed = true;
        try {
            out.write(0x3B); // GIF trailer
        } finally {
            out.close();
        }
    }

    private static final class LzwBitWriter {
        private final SubBlockWriter output;
        private int bits;
        private int bitCount;
        LzwBitWriter(SubBlockWriter output) { this.output = output; }
        void write(int value, int count) throws IOException {
            bits |= (value << bitCount);
            bitCount += count;
            while (bitCount >= 8) {
                output.write(bits & 0xFF);
                bits >>>= 8;
                bitCount -= 8;
            }
        }
        void flush() throws IOException {
            if (bitCount > 0) output.write(bits & 0xFF);
            bits = 0; bitCount = 0;
        }
    }

    private static final class SubBlockWriter {
        private final OutputStream out;
        private final byte[] block = new byte[255];
        private int count;
        SubBlockWriter(OutputStream out) { this.out = out; }
        void write(int value) throws IOException {
            block[count++] = (byte) value;
            if (count == block.length) flushBlock();
        }
        void finish() throws IOException { flushBlock(); out.write(0); }
        private void flushBlock() throws IOException {
            if (count == 0) return;
            out.write(count);
            out.write(block, 0, count);
            count = 0;
        }
    }
}
