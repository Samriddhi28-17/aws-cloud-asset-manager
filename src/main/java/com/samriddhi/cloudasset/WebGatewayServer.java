package com.samriddhi.cloudasset;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Lightweight embedded REST API server deployable on EC2 instances
 * for querying asset metadata and health status.
 */
public class WebGatewayServer {

    private final HttpServer server;
    private final CloudStorageService storageService;

    public WebGatewayServer(int port, CloudStorageService storageService) throws IOException {
        this.storageService = storageService;
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        registerRoutes();
    }

    private void registerRoutes() {
        server.createContext("/health", this::handleHealth);
        server.createContext("/api/assets", this::handleAssetLookup);
    }

    private void handleHealth(HttpExchange exchange) throws IOException {
        String response = "{\"status\":\"UP\",\"service\":\"aws-cloud-asset-manager\"}";
        sendJson(exchange, 200, response);
    }

    private void handleAssetLookup(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Method Not Allowed\"}");
            return;
        }

        String query = exchange.getRequestURI().getQuery();
        if (query == null || !query.startsWith("id=")) {
            sendJson(exchange, 400, "{\"error\":\"Missing required query parameter: id\"}");
            return;
        }

        String assetId = query.substring(3);
        Map<String, AttributeValue> item = storageService.getMetadataById(assetId);
        if (item == null || item.isEmpty()) {
            sendJson(exchange, 404, "{\"error\":\"Asset not found\"}");
            return;
        }

        String json = String.format(
                "{\"assetId\":\"%s\",\"fileName\":\"%s\",\"s3Key\":\"%s\",\"sha256\":\"%s\"}",
                item.get("assetId").s(),
                item.get("fileName").s(),
                item.get("s3Key").s(),
                item.get("sha256Checksum").s()
        );
        sendJson(exchange, 200, json);
    }

    private void sendJson(HttpExchange exchange, int statusCode, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
    }
}
