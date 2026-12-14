package com.samriddhi.cloudasset;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompletedMultipartUpload;
import software.amazon.awssdk.services.s3.model.CompletedPart;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.UploadPartRequest;
import software.amazon.awssdk.services.s3.model.UploadPartResponse;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Core service orchestrating multi-threaded chunk uploads to AWS S3
 * and atomic metadata persistence in Amazon DynamoDB.
 */
public class CloudStorageService {

    private final S3Client s3Client;
    private final DynamoDbClient dynamoDbClient;
    private final FileChunker fileChunker;
    private final String bucketName;
    private final String tableName;
    private final int threadPoolSize;

    public CloudStorageService(S3Client s3Client, DynamoDbClient dynamoDbClient,
                               FileChunker fileChunker, String bucketName,
                               String tableName, int threadPoolSize) {
        this.s3Client = s3Client;
        this.dynamoDbClient = dynamoDbClient;
        this.fileChunker = fileChunker;
        this.bucketName = bucketName;
        this.tableName = tableName;
        this.threadPoolSize = Math.max(1, threadPoolSize);
    }

    /**
     * Archives a file to S3 using multi-threaded chunk uploads if larger than a single chunk,
     * then persists asset metadata in DynamoDB.
     */
    public AssetMetadata archiveAsset(File file) throws IOException, InterruptedException, ExecutionException {
        List<byte[]> chunks = fileChunker.splitFile(file);
        String checksum = fileChunker.computeSha256(file);
        String assetId = UUID.randomUUID().toString();
        String s3Key = "assets/" + assetId + "/" + file.getName();

        if (chunks.size() <= 1) {
            byte[] payload = chunks.isEmpty() ? new byte[0] : chunks.get(0);
            PutObjectRequest putRequest = PutObjectRequest.builder()
                    .bucket(bucketName)
                    .key(s3Key)
                    .build();
            s3Client.putObject(putRequest, RequestBody.fromBytes(payload));
        } else {
            uploadMultipartParallel(s3Key, chunks);
        }

        AssetMetadata metadata = new AssetMetadata(
                assetId,
                file.getName(),
                bucketName,
                s3Key,
                file.length(),
                Math.max(1, chunks.size()),
                checksum
        );

        saveMetadataToDynamoDb(metadata);
        return metadata;
    }

    private void uploadMultipartParallel(String s3Key, List<byte[]> chunks)
            throws InterruptedException, ExecutionException {
        CreateMultipartUploadResponse createResponse = s3Client.createMultipartUpload(
                CreateMultipartUploadRequest.builder()
                        .bucket(bucketName)
                        .key(s3Key)
                        .build()
        );
        String uploadId = createResponse.uploadId();

        ExecutorService executor = Executors.newFixedThreadPool(threadPoolSize);
        List<Future<CompletedPart>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < chunks.size(); i++) {
                final int partNumber = i + 1;
                final byte[] partBytes = chunks.get(i);

                Callable<CompletedPart> uploadTask = () -> {
                    UploadPartRequest partRequest = UploadPartRequest.builder()
                            .bucket(bucketName)
                            .key(s3Key)
                            .uploadId(uploadId)
                            .partNumber(partNumber)
                            .build();
                    UploadPartResponse partResponse = s3Client.uploadPart(
                            partRequest, RequestBody.fromBytes(partBytes));
                    return CompletedPart.builder()
                            .partNumber(partNumber)
                            .eTag(partResponse.eTag())
                            .build();
                };
                futures.add(executor.submit(uploadTask));
            }

            List<CompletedPart> completedParts = new ArrayList<>();
            for (Future<CompletedPart> future : futures) {
                completedParts.add(future.get());
            }
            completedParts.sort(Comparator.comparingInt(CompletedPart::partNumber));

            s3Client.completeMultipartUpload(
                    CompleteMultipartUploadRequest.builder()
                            .bucket(bucketName)
                            .key(s3Key)
                            .uploadId(uploadId)
                            .multipartUpload(CompletedMultipartUpload.builder()
                                    .parts(completedParts)
                                    .build())
                            .build()
            );
        } finally {
            executor.shutdown();
        }
    }

    public void saveMetadataToDynamoDb(AssetMetadata metadata) {
        Map<String, AttributeValue> item = new HashMap<>();
        item.put("assetId", AttributeValue.builder().s(metadata.getAssetId()).build());
        item.put("fileName", AttributeValue.builder().s(metadata.getFileName()).build());
        item.put("s3Bucket", AttributeValue.builder().s(metadata.getS3Bucket()).build());
        item.put("s3Key", AttributeValue.builder().s(metadata.getS3Key()).build());
        item.put("fileSizeBytes", AttributeValue.builder().n(String.valueOf(metadata.getFileSizeBytes())).build());
        item.put("chunkCount", AttributeValue.builder().n(String.valueOf(metadata.getChunkCount())).build());
        item.put("sha256Checksum", AttributeValue.builder().s(metadata.getSha256Checksum()).build());
        item.put("uploadedAt", AttributeValue.builder().s(metadata.getUploadedAt()).build());

        dynamoDbClient.putItem(PutItemRequest.builder()
                .tableName(tableName)
                .item(item)
                .build());
    }

    public Map<String, AttributeValue> getMetadataById(String assetId) {
        Map<String, AttributeValue> key = new HashMap<>();
        key.put("assetId", AttributeValue.builder().s(assetId).build());

        GetItemResponse response = dynamoDbClient.getItem(GetItemRequest.builder()
                .tableName(tableName)
                .key(key)
                .build());

        return response.item();
    }
}
