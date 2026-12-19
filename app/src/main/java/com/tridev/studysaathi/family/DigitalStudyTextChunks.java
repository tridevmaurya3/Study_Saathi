package com.tridev.studysaathi.family;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Bounded, lossless UTF-8 transport for projected digital JSON; no files or binary attachments. */
public final class DigitalStudyTextChunks {
    static final int MAX_CHUNK_BYTES = 131072;
    static final int MAX_CHUNKS = 16;
    static final int MAX_RECORD_BYTES = 2097152;
    private DigitalStudyTextChunks() {}

    public static final class Encoded {
        public final List<String> chunks;
        public final int byteCount;
        public final String sha256;
        private Encoded(List<String> chunks, int bytes, String digest) {
            this.chunks = Collections.unmodifiableList(new ArrayList<>(chunks));
            byteCount = bytes;
            sha256 = digest;
        }
    }

    public static Encoded encode(String text) {
        if (text == null || text.isEmpty() || text.length() > MAX_RECORD_BYTES)
            throw new IllegalArgumentException("Digital record empty or too large");
        int total = 0, current = 0, start = 0;
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            if (cp >= 0xd800 && cp <= 0xdfff) throw new IllegalArgumentException("Invalid Unicode");
            int bytes = cp <= 0x7f ? 1 : cp <= 0x7ff ? 2 : cp <= 0xffff ? 3 : 4;
            if (total + bytes > MAX_RECORD_BYTES) throw new IllegalArgumentException("Digital record too large");
            if (current + bytes > MAX_CHUNK_BYTES) {
                parts.add(text.substring(start, i));
                start = i; current = 0;
            }
            current += bytes; total += bytes;
            i += Character.charCount(cp);
        }
        parts.add(text.substring(start));
        if (parts.size() > MAX_CHUNKS) throw new IllegalArgumentException("Too many digital chunks");
        return new Encoded(parts, total, digest(text));
    }

    public static String decode(List<String> parts, int expectedBytes, String expectedHash) {
        if (parts == null || parts.isEmpty() || parts.size() > MAX_CHUNKS
                || expectedBytes < 1 || expectedBytes > MAX_RECORD_BYTES
                || expectedHash == null || !expectedHash.matches("[a-f0-9]{64}"))
            throw new IllegalArgumentException("Invalid digital manifest");
        StringBuilder text = new StringBuilder();
        int total = 0;
        for (String part : parts) {
            if (part == null || part.isEmpty() || part.length() > MAX_CHUNK_BYTES)
                throw new IllegalArgumentException("Missing or oversized digital chunk");
            Encoded checked = encode(part);
            if (checked.chunks.size() != 1 || total + checked.byteCount > MAX_RECORD_BYTES)
                throw new IllegalArgumentException("Oversized digital chunk");
            total += checked.byteCount;
            text.append(part);
        }
        String result = text.toString();
        if (total != expectedBytes || !digest(result).equals(expectedHash))
            throw new IllegalArgumentException("Digital record integrity check failed");
        return result;
    }

    public static String digest(String text) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            char[] result = new char[64];
            String hex = "0123456789abcdef";
            for (int i = 0; i < bytes.length; i++) {
                result[i * 2] = hex.charAt((bytes[i] & 0xff) >>> 4);
                result[i * 2 + 1] = hex.charAt(bytes[i] & 0x0f);
            }
            return new String(result);
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
