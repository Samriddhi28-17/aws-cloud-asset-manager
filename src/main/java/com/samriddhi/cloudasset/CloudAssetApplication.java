package com.samriddhi.cloudasset;

import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.s3.S3Client;

import java.io.File;

/**
 * CLI & Web Utility Entrypoint for AWS S3 & DynamoDB Cloud Asset Management.
 */
public class CloudAssetApplication {

    public static void main(String[] args) throws Exception {
        String bucketName = System.getenv().getOrDefault("AWS_S3_BUCKET", "samriddhi-cloud-assets");
        String tableName = System.getenv().getOrDefault("AWS_DYNAMODB_TABLE", "CloudAssetMetadata");
        Region region = Region.of(System.getenv().getOrDefault("AWS_REGION", "ap-south-1"));

        if (args.length == 0) {
            System.out.println("Usage:");
            System.out.println("  java -jar aws-cloud-asset-manager.jar upload <file-path>");
            System.out.println("  java -jar aws-cloud-asset-manager.jar serve <port>");
            return;
        }

        S3Client s3Client = S3Client.builder().region(region).build();
        DynamoDbClient dynamoDbClient = DynamoDbClient.builder().region(region).build();
        FileChunker chunker = new FileChunker(FileChunker.DEFAULT_CHUNK_SIZE);
        CloudStorageService service = new CloudStorageService(
                s3Client, dynamoDbClient, chunker, bucketName, tableName, 4);

        if ("upload".equalsIgnoreCase(args[0]) && args.length >= 2) {
            File targetFile = new File(args[1]);
            AssetMetadata metadata = service.archiveAsset(targetFile);
            System.out.println("Successfully archived asset to AWS S3 & DynamoDB:");
            System.out.println(metadata);
        } else if ("serve".equalsIgnoreCase(args[0])) {
            int port = args.length >= 2 ? Integer.parseInt(args[1]) : 8080;
            WebGatewayServer gateway = new WebGatewayServer(port, service);
            gateway.start();
            System.out.println("EC2 Web Gateway Server listening on port " + port);
        } else {
            System.err.println("Unknown command: " + args[0]);
        }
    }
}
