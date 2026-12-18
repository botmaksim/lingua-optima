/**
 * @file HttpTransport.java
 * @brief Platform-agnostic HTTP transport interface supporting JSON, multipart file upload, and SSE streams.
 */
package com.linguaoptima.client.net;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * @brief Transport contract decoupled from concrete HTTP stacks for mockability across tests and clients.
 */
public interface HttpTransport {

    /**
     * @brief Executes an HTTP request and buffers the full response body.
     * @param method HTTP verb (GET, POST, PUT, PATCH, DELETE).
     * @param url Absolute endpoint URL.
     * @param headers Request headers.
     * @param bodyBytes Optional request payload bytes (may be null).
     * @param contentType Optional MIME content type header (e.g. application/json).
     * @return Immutable response data snapshot.
     * @throws IOException if network I/O fails.
     */
    HttpResponseData execute(
        String method,
        String url,
        Map<String, String> headers,
        byte[] bodyBytes,
        String contentType
    ) throws IOException;

    /**
     * @brief Executes a multipart/form-data POST upload.
     * @param url Absolute upload endpoint URL.
     * @param headers Request headers.
     * @param parts Ordered list of text fields and binary file parts.
     * @return Immutable response data snapshot.
     * @throws IOException if network I/O fails.
     */
    HttpResponseData uploadMultipart(
        String url,
        Map<String, String> headers,
        List<MultipartPart> parts
    ) throws IOException;

    /**
     * @brief Opens a long-lived Server-Sent Events (SSE) byte stream.
     * @param url Absolute SSE endpoint URL.
     * @param headers Request headers including Authorization.
     * @return Open stream handle that callers must close.
     * @throws IOException if stream connection fails or non-2xx HTTP status is returned.
     */
    StreamHandle openEventStream(String url, Map<String, String> headers) throws IOException;

    /** @brief Open SSE stream handle holding an InputStream and close callback. */
    interface StreamHandle extends Closeable {
        /**
         * @brief Returns live UTF-8 event stream bytes.
         * @return Connected InputStream.
         */
        InputStream inputStream();
    }

    /** @brief Immutable HTTP response snapshot containing status code, multi-value headers, and body bytes. */
    final class HttpResponseData {
        public final int statusCode;
        public final Map<String, List<String>> headers;
        public final byte[] bodyBytes;

        /**
         * @brief Constructs an HTTP response snapshot.
         * @param statusCode HTTP status code.
         * @param headers Multi-map of HTTP headers.
         * @param bodyBytes Raw response payload bytes.
         */
        public HttpResponseData(int statusCode, Map<String, List<String>> headers, byte[] bodyBytes) {
            this.statusCode = statusCode;
            this.headers = headers != null ? headers : Collections.emptyMap();
            this.bodyBytes = bodyBytes != null ? bodyBytes : new byte[0];
        }

        /**
         * @brief Decodes bodyBytes as UTF-8 text.
         * @return Decoded string.
         */
        public String bodyText() {
            return new String(bodyBytes, StandardCharsets.UTF_8);
        }

        /**
         * @brief Collects all header values matching a case-insensitive header name.
         * @param name Target header name (such as Set-Cookie).
         * @return Matching header values, never null.
         */
        public List<String> headersIgnoreCase(String name) {
            if (name == null) {
                return Collections.emptyList();
            }
            for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
                if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(name)) {
                    return entry.getValue() != null ? entry.getValue() : Collections.emptyList();
                }
            }
            return Collections.emptyList();
        }
    }

    /** @brief Immutable multipart form field or binary file attachment part. */
    final class MultipartPart {
        public final String name;
        public final String filename;
        public final String contentType;
        public final byte[] bytes;

        /**
         * @brief Constructs a plain form field part.
         * @param name Form field name.
         * @param value UTF-8 string value.
         * @return Text MultipartPart instance.
         */
        public static MultipartPart field(String name, String value) {
            return new MultipartPart(name, null, "text/plain; charset=utf-8", value.getBytes(StandardCharsets.UTF_8));
        }

        /**
         * @brief Constructs a binary file upload part.
         * @param name Form field name (e.g. file or files).
         * @param filename Original filename.
         * @param contentType MIME type (e.g. image/jpeg).
         * @param bytes Raw binary payload.
         * @return Binary file MultipartPart instance.
         */
        public static MultipartPart file(String name, String filename, String contentType, byte[] bytes) {
            return new MultipartPart(name, filename, contentType, bytes);
        }

        private MultipartPart(String name, String filename, String contentType, byte[] bytes) {
            this.name = name;
            this.filename = filename;
            this.contentType = contentType;
            this.bytes = bytes != null ? bytes : new byte[0];
        }
    }
}
