/**
 * @file SharedPreferencesTokenPersistence.kt
 * @brief Android SharedPreferences implementation of shared-client TokenPersistence.
 */
package com.linguaoptima.mobile

import android.content.SharedPreferences
import com.linguaoptima.client.net.TokenPersistence
import com.linguaoptima.client.net.TokenPersistence.SessionSnapshot
import java.util.UUID

/**
 * @brief Persists baseUrl, persistent deviceId, JWT access token, refresh token, and cached profile in SharedPreferences.
 */
class SharedPreferencesTokenPersistence(
    private val prefs: SharedPreferences
) : TokenPersistence {

    companion object {
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_CACHED_USER = "cached_user_json"
    }

    /**
     * @brief Loads current SessionSnapshot, initializing a persistent UUID deviceId if absent.
     * @return Loaded SessionSnapshot.
     */
    @Synchronized
    override fun load(): SessionSnapshot {
        val snap = SessionSnapshot()
        val storedUrl = prefs.getString(KEY_BASE_URL, TokenPersistence.DEFAULT_BASE_URL).orEmpty()
        snap.baseUrl = storedUrl.ifBlank { TokenPersistence.DEFAULT_BASE_URL }

        var devId = prefs.getString(KEY_DEVICE_ID, "").orEmpty()
        val needsDevicePersist = devId.isBlank()
        if (needsDevicePersist) {
            devId = UUID.randomUUID().toString()
        }
        snap.deviceId = devId
        snap.accessToken = prefs.getString(KEY_ACCESS_TOKEN, null)?.takeIf { it.isNotBlank() }
        snap.refreshToken = prefs.getString(KEY_REFRESH_TOKEN, null)?.takeIf { it.isNotBlank() }
        snap.cachedUserJson = prefs.getString(KEY_CACHED_USER, null)?.takeIf { it.isNotBlank() }

        if (needsDevicePersist) {
            save(snap)
        }
        return snap
    }

    /**
     * @brief Saves updated session credentials and device metadata atomically into SharedPreferences.
     * @param snapshot Session snapshot to persist.
     */
    @Synchronized
    override fun save(snapshot: SessionSnapshot) {
        val editor = prefs.edit()
        val safeUrl = snapshot.baseUrl?.takeIf { it.isNotBlank() } ?: TokenPersistence.DEFAULT_BASE_URL
        val safeDev = snapshot.deviceId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        editor.putString(KEY_BASE_URL, safeUrl)
        editor.putString(KEY_DEVICE_ID, safeDev)
        if (snapshot.accessToken != null) editor.putString(KEY_ACCESS_TOKEN, snapshot.accessToken)
        else editor.remove(KEY_ACCESS_TOKEN)
        if (snapshot.refreshToken != null) editor.putString(KEY_REFRESH_TOKEN, snapshot.refreshToken)
        else editor.remove(KEY_REFRESH_TOKEN)
        if (snapshot.cachedUserJson != null) editor.putString(KEY_CACHED_USER, snapshot.cachedUserJson)
        else editor.remove(KEY_CACHED_USER)
        editor.apply()
    }

    /**
     * @brief Clears JWT auth tokens and cached user profile while retaining server URL and deviceId.
     */
    @Synchronized
    override fun clearAuth() {
        val current = load()
        current.accessToken = null
        current.refreshToken = null
        current.cachedUserJson = null
        save(current)
    }
}
