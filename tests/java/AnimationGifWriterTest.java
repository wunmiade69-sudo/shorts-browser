package com.shorts.downloader;

import java.io.File;
import java.io.FileInputStream;
import java.nio.file.Files;
import java.util.Arrays;

public final class AnimationGifWriterTest {
    public static void main(String[] args) throws Exception {
        File file = File.createTempFile("animation-gif-test", ".gif");
        try {
            int[] first = new int[16 * 12];
            int[] second = new int[16 * 12];
            Arrays.fill(first, 0xFFFF0000);
            Arrays.fill(second, 0xFF00FF00);
            try (AnimationGifWriter writer = new AnimationGifWriter(file, 16, 12, 10)) {
                writer.addFrame(first);
                writer.addFrame(second);
                if (writer.getFrameCount() != 2) throw new AssertionError("frame count");
            }
            byte[] bytes = Files.readAllBytes(file.toPath());
            if (bytes.length < 800) throw new AssertionError("GIF is unexpectedly small");
            if (!new String(bytes, 0, 6, "US-ASCII").equals("GIF89a")) throw new AssertionError("header");
            if ((bytes[bytes.length - 1] & 0xFF) != 0x3B) throw new AssertionError("trailer");
            int frames = 0;
            for (int i = 0; i < bytes.length - 1; i++) if ((bytes[i] & 0xFF) == 0x2C) frames++;
            if (frames != 2) throw new AssertionError("expected 2 frames, got " + frames);
            System.out.println("AnimationGifWriterTest: all checks passed");
        } finally { file.delete(); }
    }
}
