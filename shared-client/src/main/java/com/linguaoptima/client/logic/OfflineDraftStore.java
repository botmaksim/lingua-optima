/**
 * @file OfflineDraftStore.java
 * @brief Shared JSON file persistence for offline essay/task drafts and queued submissions.
 */
package com.linguaoptima.client.logic;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.linguaoptima.client.dto.SubmissionModels.TextSubmissionPayload;
import com.linguaoptima.client.net.JsonCodec;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * @brief Cross-platform local storage for unsent homework drafts and retry queues when network connectivity drops.
 */
public class OfflineDraftStore {
    private final File storeFile;

    /** @brief Internal serializable draft state container. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DraftState {
        public Map<String, String> textDrafts = new LinkedHashMap<>();
        public List<TextSubmissionPayload> pendingQueue = new ArrayList<>();
    }

    /**
     * @brief Creates an OfflineDraftStore targeting the given JSON file path.
     * @param storeFile Backing file on Desktop disk or Android internal files directory.
     */
    public OfflineDraftStore(File storeFile) {
        this.storeFile = storeFile;
    }

    /**
     * @brief Persists an in-progress draft text keyed by task or essay identifier.
     * @param key Draft identifier (e.g. taskId or "essay").
     * @param content Draft text body.
     */
    public synchronized void saveDraft(String key, String content) {
        if (key == null || key.isBlank()) {
            return;
        }
        DraftState state = loadState();
        if (content == null || content.isBlank()) {
            state.textDrafts.remove(key);
        } else {
            state.textDrafts.put(key, content);
        }
        writeState(state);
    }

    /**
     * @brief Retrieves saved draft text for the specified identifier.
     * @param key Draft identifier.
     * @return Saved text or empty string if none saved.
     */
    public synchronized String getDraft(String key) {
        if (key == null) {
            return "";
        }
        return loadState().textDrafts.getOrDefault(key, "");
    }

    /**
     * @brief Enqueues a failed TextSubmissionPayload for deferred retry when back online.
     * @param payload Submission payload to queue.
     */
    public synchronized void enqueueSubmission(TextSubmissionPayload payload) {
        if (payload == null) {
            return;
        }
        DraftState state = loadState();
        state.pendingQueue.add(payload);
        writeState(state);
    }

    /**
     * @brief Returns snapshot of all queued submissions awaiting network delivery.
     * @return List of pending TextSubmissionPayload objects.
     */
    public synchronized List<TextSubmissionPayload> listPendingSubmissions() {
        return new ArrayList<>(loadState().pendingQueue);
    }

    /**
     * @brief Clears pending queue entries up to the specified delivered count.
     * @param remaining Unsent tail list to keep.
     */
    public synchronized void replacePendingQueue(List<TextSubmissionPayload> remaining) {
        DraftState state = loadState();
        state.pendingQueue = remaining != null ? new ArrayList<>(remaining) : new ArrayList<>();
        writeState(state);
    }

    private DraftState loadState() {
        if (!storeFile.exists() || !storeFile.isFile()) {
            return new DraftState();
        }
        try {
            String raw = Files.readString(storeFile.toPath(), StandardCharsets.UTF_8);
            DraftState parsed = JsonCodec.fromJson(raw, DraftState.class);
            if (parsed != null) {
                if (parsed.textDrafts == null) {
                    parsed.textDrafts = new LinkedHashMap<>();
                }
                if (parsed.pendingQueue == null) {
                    parsed.pendingQueue = new ArrayList<>();
                }
                return parsed;
            }
        } catch (Exception ignored) {
            // Reset corrupt cache cleanly
        }
        return new DraftState();
    }

    private void writeState(DraftState state) {
        File parent = storeFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        try {
            Files.writeString(storeFile.toPath(), JsonCodec.toJson(state), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to persist offline drafts", e);
        }
    }
}
