/**
 * @file OkHttpTransport.java
 * @brief Cross-platform OkHttp 4 implementation of HttpTransport shared by Desktop Swing and Android Kotlin.
 */
package com.linguaoptima.client.net;

import okhttp3.Headers;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * @brief Production HTTP transport backed by OkHttp supporting PATCH, multipart uploads, and SSE streams.
 */
public class OkHttpTransport implements HttpTransport {
    private static final MediaType JSON_MEDIA = MediaType.get("application/json; charset=utf-8");

    private final OkHttpClient client;
    private final OkHttpClient sseClient;

    /**
     * @brief Creates an OkHttpTransport with standard platform timeouts (10s connect, 45s read).
     */
    public OkHttpTransport() {
        this(new OkHttpClient.Builder()
            .connectTimeout(Duration.ofSeconds(10))
            .writeTimeout(Duration.ofSeconds(30))
            .readTimeout(Duration.ofSeconds(45))
            .build());
    }

    /**
     * @brief Creates an OkHttpTransport wrapping a custom OkHttpClient instance.
     * @param baseClient Configured OkHttpClient.
     */
    public OkHttpTransport(OkHttpClient baseClient) {
        this.client = baseClient;
        this.sseClient = baseClient.newBuilder()
            .readTimeout(Duration.ZERO)
            .build();
    }

    @Override
    public HttpResponseData execute(
        String method,
        String url,
        Map<String, String> headers,
        byte[] bodyBytes,
        String contentType
    ) throws IOException {
        Request.Builder builder = new Request.Builder().url(url);
        applyHeaders(builder, headers);

        String upper = method.toUpperCase();
        boolean expectsBody = "POST".equals(upper) || "PUT".equals(upper) || "PATCH".equals(upper);
        RequestBody body = null;
        if (expectsBody) {
            byte[] payload = bodyBytes != null ? bodyBytes : new byte[0];
            MediaType mediaType = contentType != null ? MediaType.parse(contentType) : JSON_MEDIA;
            body = RequestBody.create(payload, mediaType);
        } else if ("DELETE".equals(upper) && bodyBytes != null && bodyBytes.length > 0) {
            MediaType mediaType = contentType != null ? MediaType.parse(contentType) : JSON_MEDIA;
            body = RequestBody.create(bodyBytes, mediaType);
        }

        builder.method(upper, body);
        try (Response response = client.newCall(builder.build()).execute()) {
            ResponseBody respBody = response.body();
            byte[] bytes = respBody != null ? respBody.bytes() : new byte[0];
            return new HttpResponseData(response.code(), response.headers().toMultimap(), bytes);
        }
    }

    @Override
    public HttpResponseData uploadMultipart(
        String url,
        Map<String, String> headers,
        List<MultipartPart> parts
    ) throws IOException {
        MultipartBody.Builder mpBuilder = new MultipartBody.Builder().setType(MultipartBody.FORM);
        for (MultipartPart part : parts) {
            if (part.filename != null) {
                MediaType mediaType = MediaType.parse(part.contentType != null ? part.contentType : "application/octet-stream");
                mpBuilder.addFormDataPart(part.name, part.filename, RequestBody.create(part.bytes, mediaType));
            } else {
                mpBuilder.addFormDataPart(part.name, new String(part.bytes, java.nio.charset.StandardCharsets.UTF_8));
            }
        }

        Request.Builder builder = new Request.Builder().url(url).post(mpBuilder.build());
        applyHeaders(builder, headers);
        try (Response response = client.newCall(builder.build()).execute()) {
            ResponseBody respBody = response.body();
            byte[] bytes = respBody != null ? respBody.bytes() : new byte[0];
            return new HttpResponseData(response.code(), response.headers().toMultimap(), bytes);
        }
    }

    @Override
    public StreamHandle openEventStream(String url, Map<String, String> headers) throws IOException {
        Request.Builder builder = new Request.Builder()
            .url(url)
            .header("Accept", "text/event-stream");
        applyHeaders(builder, headers);

        Response response = sseClient.newCall(builder.build()).execute();
        if (!response.isSuccessful() || response.body() == null) {
            int code = response.code();
            response.close();
            throw new IOException("SSE connection rejected with HTTP " + code);
        }

        InputStream stream = response.body().byteStream();
        return new StreamHandle() {
            @Override
            public InputStream inputStream() {
                return stream;
            }

            @Override
            public void close() throws IOException {
                response.close();
            }
        };
    }

    private static void applyHeaders(Request.Builder builder, Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) {
            return;
        }
        Headers.Builder hb = new Headers.Builder();
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                hb.add(entry.getKey(), entry.getValue());
            }
        }
        builder.headers(hb.build());
    }
}
