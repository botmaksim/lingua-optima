/**
 * @file TokenPersistence.java
 * @brief Cross-platform session persistence interface with in-memory and desktop properties implementations.
 */
package com.linguaoptima.client.net;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.UUID;

/**
 * @brief Storage abstraction persisting base URL, device ID, access/refresh tokens, and user snapshot.
 */
public interface TokenPersistence {
    /** @brief Default production API base URL for native clients. */
    String DEFAULT_BASE_URL = "https://linguaoptima.mybsu.online";

    /**
     * @brief Immutable snapshot of saved authentication session fields.
     */
    final class SessionSnapshot {
        public String baseUrl = DEFAULT_BASE_URL;
        public String deviceId;
        public String accessToken;
        public String refreshToken;
        public String cachedUserJson;
    }

    /**
     * @brief Loads persisted session fields (or fresh defaults if empty).
     * @return Loaded SessionSnapshot, never null.
     */
    SessionSnapshot load();

    /**
     * @brief Saves updated session fields to backing storage.
     * @param snapshot Snapshot to persist.
     */
    void save(SessionSnapshot snapshot);

    /**
     * @brief Clears access/refresh tokens and cached user profile while retaining deviceId and baseUrl.
     */
    void clearAuth();

    /**
     * @brief In-memory TokenPersistence suitable for ephemeral sessions and unit tests.
     */
    final class InMemory implements TokenPersistence {
        private SessionSnapshot current = new SessionSnapshot();

        /** @brief Constructs an empty InMemory session store with generated deviceId. */
        public InMemory() {
            current.deviceId = UUID.randomUUID().toString();
        }

        @Override
        public synchronized SessionSnapshot load() {
            SessionSnapshot copy = new SessionSnapshot();
            copy.baseUrl = current.baseUrl;
            copy.deviceId = current.deviceId;
            copy.accessToken = current.accessToken;
            copy.refreshToken = current.refreshToken;
            copy.cachedUserJson = current.cachedUserJson;
            return copy;
        }

        @Override
        public synchronized void save(SessionSnapshot snapshot) {
            SessionSnapshot copy = new SessionSnapshot();
            copy.baseUrl = snapshot.baseUrl != null && !snapshot.baseUrl.isBlank()
                ? snapshot.baseUrl : DEFAULT_BASE_URL;
            copy.deviceId = snapshot.deviceId != null && !snapshot.deviceId.isBlank()
                ? snapshot.deviceId : current.deviceId;
            copy.accessToken = snapshot.accessToken;
            copy.refreshToken = snapshot.refreshToken;
            copy.cachedUserJson = snapshot.cachedUserJson;
            this.current = copy;
        }

        @Override
        public synchronized void clearAuth() {
            current.accessToken = null;
            current.refreshToken = null;
            current.cachedUserJson = null;
        }
    }

    /**
     * @brief File-backed Java Properties implementation for Swing Desktop session persistence.
     */
    final class PropertiesFile implements TokenPersistence {
        private final File file;

        /**
         * @brief Creates a properties-file persistence store targeting the specified file.
         * @param file Backing properties file on disk.
         */
        public PropertiesFile(File file) {
            this.file = file;
        }

        @Override
        public synchronized SessionSnapshot load() {
            SessionSnapshot s = new SessionSnapshot();
            Properties props = new Properties();
            if (file.exists() && file.isFile()) {
                try (FileInputStream fis = new FileInputStream(file)) {
                    props.load(new java.io.InputStreamReader(fis, StandardCharsets.UTF_8));
                } catch (IOException ignored) {
                }
            }
            String url = props.getProperty("baseUrl", DEFAULT_BASE_URL);
            s.baseUrl = url.isBlank() ? DEFAULT_BASE_URL : url;
            String dev = props.getProperty("deviceId", "");
            s.deviceId = dev.isBlank() ? UUID.randomUUID().toString() : dev;
            s.accessToken = emptyToNull(props.getProperty("accessToken"));
            s.refreshToken = emptyToNull(props.getProperty("refreshToken"));
            s.cachedUserJson = emptyToNull(props.getProperty("cachedUserJson"));
            if (dev.isBlank()) {
                save(s);
            }
            return s;
        }

        @Override
        public synchronized void save(SessionSnapshot snapshot) {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            Properties props = new Properties();
            props.setProperty("baseUrl", snapshot.baseUrl != null && !snapshot.baseUrl.isBlank()
                ? snapshot.baseUrl : DEFAULT_BASE_URL);
            props.setProperty("deviceId", snapshot.deviceId != null && !snapshot.deviceId.isBlank()
                ? snapshot.deviceId : UUID.randomUUID().toString());
            if (snapshot.accessToken != null) {
                props.setProperty("accessToken", snapshot.accessToken);
            }
            if (snapshot.refreshToken != null) {
                props.setProperty("refreshToken", snapshot.refreshToken);
            }
            if (snapshot.cachedUserJson != null) {
                props.setProperty("cachedUserJson", snapshot.cachedUserJson);
            }
            try (FileOutputStream fos = new FileOutputStream(file)) {
                props.store(new java.io.OutputStreamWriter(fos, StandardCharsets.UTF_8), "Lingua Optima Session");
            } catch (IOException e) {
                throw new IllegalStateException("Failed to write session properties", e);
            }
        }

        @Override
        public synchronized void clearAuth() {
            SessionSnapshot cur = load();
            cur.accessToken = null;
            cur.refreshToken = null;
            cur.cachedUserJson = null;
            save(cur);
        }

        private static String emptyToNull(String value) {
            return value == null || value.isBlank() ? null : value;
        }
    }
}
