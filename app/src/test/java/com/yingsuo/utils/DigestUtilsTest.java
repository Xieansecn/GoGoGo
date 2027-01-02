package com.yingsuo.utils;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class DigestUtilsTest {

    @Test
    public void sha256MatchesKnownVector() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                DigestUtils.sha256Hex("abc".getBytes(StandardCharsets.UTF_8)));
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                DigestUtils.sha256Hex(new byte[0]));
    }

    @Test
    public void sha256FileMatchesByteDigest() throws Exception {
        File tmp = File.createTempFile("digest", ".bin");
        try {
            byte[] data = "release-apk".getBytes(StandardCharsets.UTF_8);
            Files.write(tmp.toPath(), data);
            assertEquals(DigestUtils.sha256Hex(data), DigestUtils.sha256Hex(tmp));
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }
}
