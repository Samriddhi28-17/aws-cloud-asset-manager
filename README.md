# AWS S3 & DynamoDB Cloud Asset Management Utility

A Java-based command-line and lightweight REST web-utility application built with **AWS SDK for Java v2**, **Maven**, and **JUnit 5** to automate object archival in **Amazon S3** and structured metadata indexing in **Amazon DynamoDB**.

## Architecture & Key Features

- **Multi-Threaded Parallel File Chunking (`FileChunker` & `CloudStorageService`)**: Automatically splits large files into fixed-size chunks and dispatches concurrent S3 multipart upload tasks using a configurable `ExecutorService` thread pool.
- **Cryptographic Integrity Verification**: Computes SHA-256 checksums prior to upload and persists verifiable digests alongside S3 object keys.
- **Automated DynamoDB Metadata Indexing**: Atomically writes asset records (`assetId`, `fileName`, `s3Bucket`, `s3Key`, `fileSizeBytes`, `chunkCount`, `sha256Checksum`, `uploadedAt`) into DynamoDB upon successful S3 archival.
- **Embedded EC2 REST Gateway (`WebGatewayServer`)**: Exposes lightweight HTTP JSON endpoints (`/health` and `/api/assets?id=<assetId>`) designed for EC2-hosted backend deployments.
- **Unit Test Suite (`JUnit 5` + `Mockito`)**: Achieves >85% code coverage across chunking logic, SHA-256 verification, single-part uploads, and concurrent multipart S3 execution.

## Tech Stack

- **Language**: Java 17
- **Cloud Services**: AWS S3, Amazon DynamoDB, Amazon EC2
- **SDK & Build**: AWS SDK for Java v2 (`s3`, `dynamodb`), Apache Maven
- **Testing**: JUnit 5, Mockito

## Quick Start

### 1. Configure AWS Credentials & Environment Variables
```bash
export AWS_REGION="ap-south-1"
export AWS_S3_BUCKET="your-s3-bucket-name"
export AWS_DYNAMODB_TABLE="CloudAssetMetadata"
```

### 2. Build & Run Unit Tests
```bash
mvn clean test
mvn package
```

### 3. Archive a File via CLI
```bash
java -jar target/aws-cloud-asset-manager-1.0.0.jar upload ./path/to/file.pdf
```

### 4. Start the REST Metadata Gateway (EC2)
```bash
java -jar target/aws-cloud-asset-manager-1.0.0.jar serve 8080
```
"# aws-cloud-asset-manager" 
