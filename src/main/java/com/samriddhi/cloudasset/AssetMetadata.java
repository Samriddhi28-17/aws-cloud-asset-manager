package com.samriddhi.cloudasset;

import java.time.Instant;
import java.util.Objects;

/**
 * Domain model representing a cloud-archived asset and its DynamoDB metadata record.
 */
public class AssetMetadata {
    private final String assetId;
    private final String fileName;
    private final String s3Bucket;
    private final String s3Key;
    private final long fileSizeBytes;
    private final int chunkCount;
    private final String sha256Checksum;
    private final String uploadedAt;

    public AssetMetadata(String assetId, String fileName, String s3Bucket, String s3Key,
                         long fileSizeBytes, int chunkCount, String sha256Checksum) {
        this.assetId = Objects.requireNonNull(assetId, "assetId cannot be null");
        this.fileName = Objects.requireNonNull(fileName, "fileName cannot be null");
        this.s3Bucket = Objects.requireNonNull(s3Bucket, "s3Bucket cannot be null");
        this.s3Key = Objects.requireNonNull(s3Key, "s3Key cannot be null");
        this.fileSizeBytes = fileSizeBytes;
        this.chunkCount = chunkCount;
        this.sha256Checksum = sha256Checksum;
        this.uploadedAt = Instant.now().toString();
    }

    public String getAssetId() {
        return assetId;
    }

    public String getFileName() {
        return fileName;
    }

    public String getS3Bucket() {
        return s3Bucket;
    }

    public String getS3Key() {
        return s3Key;
    }

    public long getFileSizeBytes() {
        return fileSizeBytes;
    }

    public int getChunkCount() {
        return chunkCount;
    }

    public String getSha256Checksum() {
        return sha256Checksum;
    }

    public String getUploadedAt() {
        return uploadedAt;
    }

    @Override
    public String toString() {
        return "AssetMetadata{" +
                "assetId='" + assetId + '\'' +
                ", fileName='" + fileName + '\'' +
                ", s3Bucket='" + s3Bucket + '\'' +
                ", s3Key='" + s3Key + '\'' +
                ", fileSizeBytes=" + fileSizeBytes +
                ", chunkCount=" + chunkCount +
                ", uploadedAt='" + uploadedAt + '\'' +
                '}';
    }
}
