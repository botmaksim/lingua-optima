/**
 * @file SseNotificationClient.java
 * @brief Lightweight Server-Sent Events (SSE) parser and listener shared across Desktop and Mobile clients.
 */
package com.linguaoptima.client.net;

import com.linguaoptima.client.dto.EducatorModels.NotificationItem;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/**
 * @brief Parses Server-Sent Events streams from /api/notifications/stream cleanly without external libraries.
 */
public final class SseNotificationClient {
    private SseNotificationClient() {
    }

    /**
     * @brief Consumes an SSE InputStream line-by-line and dispatches parsed NotificationItem objects.
     *
     * @param input Connected SSE byte stream.
     * @param onNotification Callback invoked on each valid notification event.
     * @throws IOException if underlying stream read fails.
     */
    public static void consumeStream(InputStream input, Consumer<NotificationItem> onNotification) throws IOException {
        if (input == null || onNotification == null) {
            return;
        }
        BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
        StringBuilder dataBuf = new StringBuilder();
        String eventName = null;
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.isEmpty()) {
                dispatchEvent(eventName, dataBuf.toString().trim(), onNotification);
                eventName = null;
                dataBuf.setLength(0);
                continue;
            }
            if (line.startsWith(":")) {
                continue;
            }
            if (line.startsWith("event:")) {
                eventName = line.substring("event:".length()).trim();
            } else if (line.startsWith("data:")) {
                if (dataBuf.length() > 0) {
                    dataBuf.append('\n');
                }
                dataBuf.append(line.substring("data:".length()).trim());
            }
        }
        if (dataBuf.length() > 0) {
            dispatchEvent(eventName, dataBuf.toString().trim(), onNotification);
        }
    }

    private static void dispatchEvent(String eventName, String payload, Consumer<NotificationItem> onNotification) {
        if (payload.isEmpty() || !payload.startsWith("{")) {
            return;
        }
        if (eventName == null || "notification".equals(eventName) || "message".equals(eventName)) {
            try {
                NotificationItem item = JsonCodec.fromJson(payload, NotificationItem.class);
                if (item != null && item.id != null) {
                    onNotification.accept(item);
                }
            } catch (RuntimeException ignored) {
                // Ignore non-notification JSON payloads such as handshake metadata
            }
        }
    }
}
