package com.jerkins.dsl.api;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

public final class PipelineDslHttpServer {
    private final HttpServer server;

    private PipelineDslHttpServer(HttpServer server) {
        this.server = server;
    }

    public static PipelineDslHttpServer create(int port, PipelineDslApi api) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/api/pipeline-dsl/validate", new ApiHandler(api, "validate"));
        server.createContext("/api/pipeline-dsl/preview", new ApiHandler(api, "preview"));
        server.createContext("/api/pipeline-dsl/save", new ApiHandler(api, "save"));
        server.createContext("/api/pipeline-dsl/run", new ApiHandler(api, "run"));
        return new PipelineDslHttpServer(server);
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
    }

    public int getPort() {
        return server.getAddress().getPort();
    }

    private static final class ApiHandler implements HttpHandler {
        private final PipelineDslApi api;
        private final String action;

        private ApiHandler(PipelineDslApi api, String action) {
            this.api = api;
            this.action = action;
        }

        public void handle(HttpExchange exchange) throws IOException {
            PipelineDslApiResult result;
            if (!"POST".equals(exchange.getRequestMethod())) {
                result = new PipelineDslApiResult(405,
                        "{\"success\":false,\"valid\":false,\"errors\":[{\"path\":\"request.method\",\"code\":\"METHOD_NOT_ALLOWED\",\"message\":\"Only POST is supported.\",\"severity\":\"error\"}],\"warnings\":[],\"jenkinsfile\":null}");
            } else {
                String body = readBody(exchange.getRequestBody());
                String contentType = first(exchange.getRequestHeaders(), "Content-Type");
                if ("validate".equals(action)) {
                    result = api.validate(body, contentType);
                } else if ("save".equals(action)) {
                    result = api.save(body, contentType);
                } else if ("run".equals(action)) {
                    result = api.run(body, contentType);
                } else {
                    result = api.preview(body, contentType);
                }
            }
            byte[] bytes = result.getBody().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(result.getStatusCode(), bytes.length);
            OutputStream output = exchange.getResponseBody();
            try {
                output.write(bytes);
            } finally {
                output.close();
            }
        }

        private static String readBody(InputStream input) throws IOException {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            int total = 0;
            while ((count = input.read(buffer)) != -1) {
                total += count;
                if (total > PipelineDslApi.MAX_REQUEST_BYTES) {
                    output.write(buffer, 0, count);
                    break;
                }
                output.write(buffer, 0, count);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }

        private static String first(Headers headers, String name) {
            return headers.getFirst(name);
        }
    }
}
