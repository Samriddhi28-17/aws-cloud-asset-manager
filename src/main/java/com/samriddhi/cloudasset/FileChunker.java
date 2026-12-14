package com.samriddhi.cloudasset;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;

/**
 * Splits large files into fixed-size byte chunks for parallel multi-part S3 archival
 * and computes SHA-256 integrity digests.
 */
public class FileChunker {

    public static final int DEFAULT_CHUNK_SIZE = 5 * 1024 * 1024; // 5 MB (AWS S3 minimum multipart size)

    private final int chunkSizeBytes;

    public FileChunker() {
        this(DEFAULT_CHUNK_SIZE);
    }

    public FileChunker(int chunkSizeBytes) {
        if (chunkSizeBytes <= 0) {
            throw new IllegalArgumentException("Chunk size must be positive.");
        }
        this.chunkSizeBytes = chunkSizeBytes;
    }

    public List<byte[]> splitFile(File file) throws IOException {
        if (file == null || !file.exists() || !file.isFile()) {
            throw new IOException("Invalid file provided for chunking.");
        }

        List<byte[]> chunks = new ArrayList<>();
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] buffer = new byte[chunkSizeBytes];
            int bytesRead;
            while ((bytesRead = fis.read(buffer)) != -1) {
                if (bytesRead == chunkSizeBytes) {
                    chunks.add(Arrays.copyOf(buffer, buffer.length));
                } else {
                    chunks.add(Arrays.copyOf(buffer, bytesRead));
                }
            }
        }
        return chunks;
    }

    public String computeSha256(File file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (FileInputStream fis = new FileInputStream(file)) {
                byte[] buffer = new byte[8192];
                int bytesRead;
                while ((bytesRead = fis.read(buffer)) != -1) {
                    digest.update(buffer, 0, bytesRead);
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    public int getChunkSizeBytes() {
        return chunkSizeBytes;
    }
}
