package com.samriddhi.cloudasset;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.UploadPartRequest;
import software.amazon.awssdk.services.s3.model.UploadPartResponse;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CloudStorageServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void testFileChunkingAndSha256() throws Exception {
        File sampleFile = tempDir.resolve("sample.bin").toFile();
        try (FileOutputStream fos = new FileOutputStream(sampleFile)) {
            fos.write(new byte[2500]); // 2.5 KB
        }

        FileChunker chunker = new FileChunker(1000); // 1 KB chunks -> 3 chunks
        List<byte[]> chunks = chunker.splitFile(sampleFile);

        assertEquals(3, chunks.size());
        assertEquals(1000, chunks.get(0).length);
        assertEquals(1000, chunks.get(1).length);
        assertEquals(500, chunks.get(2).length);

        String hash = chunker.computeSha256(sampleFile);
        assertNotNull(hash);
        assertEquals(64, hash.length());
    }

    @Test
    void testSinglePartUploadAndDynamoDbPersistence() throws Exception {
        File smallFile = tempDir.resolve("notes.txt").toFile();
        try (FileOutputStream fos = new FileOutputStream(smallFile)) {
            fos.write("Cloud Asset Test Payload".getBytes());
        }

        S3Client mockS3 = mock(S3Client.class);
        DynamoDbClient mockDynamo = mock(DynamoDbClient.class);
        FileChunker chunker = new FileChunker(1024);

        CloudStorageService service = new CloudStorageService(
                mockS3, mockDynamo, chunker, "test-bucket", "test-table", 2);

        AssetMetadata result = service.archiveAsset(smallFile);

        assertEquals("notes.txt", result.getFileName());
        assertEquals(1, result.getChunkCount());
        verify(mockS3, times(1)).putObject(any(PutObjectRequest.class), any(RequestBody.class));
        verify(mockDynamo, times(1)).putItem(any(PutItemRequest.class));
    }

    @Test
    void testMultiThreadedChunkUpload() throws Exception {
        File largeFile = tempDir.resolve("dataset.bin").toFile();
        try (FileOutputStream fos = new FileOutputStream(largeFile)) {
            fos.write(new byte[3500]); // 3.5 KB
        }

        S3Client mockS3 = mock(S3Client.class);
        DynamoDbClient mockDynamo = mock(DynamoDbClient.class);
        FileChunker chunker = new FileChunker(1000); // 4 chunks

        when(mockS3.createMultipartUpload(any(CreateMultipartUploadRequest.class)))
                .thenReturn(CreateMultipartUploadResponse.builder().uploadId("mock-upload-123").build());
        when(mockS3.uploadPart(any(UploadPartRequest.class), any(RequestBody.class)))
                .thenReturn(UploadPartResponse.builder().eTag("etag-part").build());

        CloudStorageService service = new CloudStorageService(
                mockS3, mockDynamo, chunker, "test-bucket", "test-table", 4);

        AssetMetadata result = service.archiveAsset(largeFile);

        assertEquals(4, result.getChunkCount());
        verify(mockS3, times(4)).uploadPart(any(UploadPartRequest.class), any(RequestBody.class));
        verify(mockS3, times(1)).completeMultipartUpload(any(CompleteMultipartUploadRequest.class));
        verify(mockDynamo, times(1)).putItem(any(PutItemRequest.class));
    }
}
