/**
 * @file AppSessionController.java
 * @brief Observable authentication, profile, quota, and notification coordinator shared by Desktop and Mobile.
 */
package com.linguaoptima.client.logic;

import com.linguaoptima.client.dto.AuthModels.*;
import com.linguaoptima.client.dto.EducatorModels.*;
import com.linguaoptima.client.model.enums.CefrLevel;
import com.linguaoptima.client.model.enums.ClientEnums.Role;
import com.linguaoptima.client.net.ApiException;
import com.linguaoptima.client.net.LinguaOptimaApiClient;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * @brief Stateful controller coordinating authenticated user state, usage limits, notifications, and role switches.
 */
public class AppSessionController {
    /** @brief Listener notified whenever user profile, usage quotas, or notifications change. */
    public interface SessionListener {
        /**
         * @brief Invoked synchronously on state mutation.
         * @param controller Owning controller reference.
         */
        void onSessionChanged(AppSessionController controller);
    }

    private final LinguaOptimaApiClient apiClient;
    private final CopyOnWriteArrayList<SessionListener> listeners = new CopyOnWriteArrayList<>();
    private UserProfile currentUser;
    private SubscriptionInfo subscription;
    private UsageInfo usage;
    private List<NotificationItem> notifications = Collections.emptyList();
    private int unreadCount;

    /**
     * @brief Constructs a session controller wrapping the shared REST client.
     * @param apiClient Configured API client instance.
     */
    public AppSessionController(LinguaOptimaApiClient apiClient) {
        this.apiClient = apiClient;
    }

    /**
     * @brief Registers a reactive state observer.
     * @param listener Callback listener.
     */
    public void addListener(SessionListener listener) {
        if (listener != null) {
            listeners.addIfAbsent(listener);
        }
    }

    /**
     * @brief Unregisters a previously registered observer.
     * @param listener Callback listener.
     */
    public void removeListener(SessionListener listener) {
        listeners.remove(listener);
    }

    /**
     * @brief Exposes underlying REST API client.
     * @return Bound LinguaOptimaApiClient.
     */
    public LinguaOptimaApiClient getApiClient() {
        return apiClient;
    }

    /** @brief Returns current authenticated user profile or null. */
    public UserProfile getCurrentUser() {
        return currentUser;
    }

    /** @brief Returns active subscription tier snapshot or null. */
    public SubscriptionInfo getSubscription() {
        return subscription;
    }

    /** @brief Returns current weekly usage counter snapshot or null. */
    public UsageInfo getUsage() {
        return usage;
    }

    /** @brief Returns immutable list of loaded notifications. */
    public List<NotificationItem> getNotifications() {
        return notifications;
    }

    /** @brief Returns current unread notification badge counter. */
    public int getUnreadCount() {
        return unreadCount;
    }

    /** @brief Returns true when a user session is actively loaded. */
    public boolean isAuthenticated() {
        return currentUser != null;
    }

    /** @brief Returns true when authenticated user has Educator or Admin privileges. */
    public boolean isEducator() {
        return currentUser != null && (currentUser.role == Role.TEACHER || currentUser.role == Role.ADMIN);
    }

    /**
     * @brief Attempts silent token restoration on startup using persisted refresh token.
     * @return True if session was restored successfully, false otherwise.
     */
    public boolean bootstrapSession() {
        var snapshot = apiClient.getSessionSnapshot();
        if (snapshot.refreshToken == null && snapshot.accessToken == null) {
            return false;
        }
        try {
            if (snapshot.accessToken == null && snapshot.refreshToken != null) {
                TokenBundle refreshed = apiClient.refreshSession();
                this.currentUser = refreshed != null && refreshed.user != null ? refreshed.user : apiClient.getMe();
            } else {
                this.currentUser = apiClient.getMe();
            }
            refreshDashboardMeta();
            notifyListeners();
            return true;
        } catch (ApiException ex) {
            apiClient.clearSession();
            resetLocalState();
            return false;
        }
    }

    /**
     * @brief Signs in with email and password and initializes dashboard metadata.
     * @param email User email.
     * @param password Plaintext password.
     * @return Signed-in UserProfile.
     */
    public UserProfile login(String email, String password) {
        TokenBundle bundle = apiClient.login(email, password);
        this.currentUser = bundle != null ? bundle.user : apiClient.getMe();
        refreshDashboardMeta();
        notifyListeners();
        return this.currentUser;
    }

    /**
     * @brief Registers a new account and initializes session state.
     * @param request Registration payload.
     * @return Created UserProfile.
     */
    public UserProfile register(RegisterRequest request) {
        TokenBundle bundle = apiClient.register(request);
        this.currentUser = bundle != null ? bundle.user : apiClient.getMe();
        refreshDashboardMeta();
        notifyListeners();
        return this.currentUser;
    }

    /**
     * @brief Signs out cleanly from server and clears local credentials and cached data.
     */
    public void logout() {
        apiClient.logout();
        resetLocalState();
    }

    /**
     * @brief Updates user profile settings or toggles Student/Teacher workspace role.
     * @param update Request payload with changed fields.
     * @return Updated UserProfile.
     */
    public UserProfile updateProfile(UpdateUserRequest update) {
        this.currentUser = apiClient.updateProfile(update);
        notifyListeners();
        return this.currentUser;
    }

    /**
     * @brief Toggles quickly between STUDENT and TEACHER roles via PUT /api/users/me.
     * @return Updated UserProfile with switched role.
     */
    public UserProfile toggleRole() {
        if (currentUser == null) {
            throw new IllegalStateException("Cannot switch role when unauthenticated");
        }
        UpdateUserRequest req = new UpdateUserRequest();
        req.role = currentUser.role == Role.TEACHER ? Role.STUDENT : Role.TEACHER;
        req.fullName = currentUser.fullName;
        req.displayAlias = currentUser.displayAlias;
        req.cefrLevel = currentUser.cefrLevel != null ? currentUser.cefrLevel : CefrLevel.B1;
        return updateProfile(req);
    }

    /**
     * @brief Refreshes subscription, weekly usage counters, and notifications from backend.
     */
    public void refreshDashboardMeta() {
        if (currentUser == null) {
            return;
        }
        try {
            this.subscription = apiClient.getSubscription();
        } catch (ApiException ignored) {
        }
        try {
            this.usage = apiClient.getUsage();
        } catch (ApiException ignored) {
        }
        try {
            List<NotificationItem> fetched = apiClient.getNotifications();
            this.notifications = Collections.unmodifiableList(fetched);
            this.unreadCount = (int) fetched.stream().filter(n -> !n.isRead).count();
        } catch (ApiException ignored) {
        }
        notifyListeners();
    }

    /**
     * @brief Marks all notifications as read server-side and updates local unread counter.
     */
    public void markAllNotificationsRead() {
        apiClient.markAllNotificationsRead();
        if (!notifications.isEmpty()) {
            for (NotificationItem item : notifications) {
                item.isRead = true;
            }
        }
        this.unreadCount = 0;
        notifyListeners();
    }

    private void resetLocalState() {
        this.currentUser = null;
        this.subscription = null;
        this.usage = null;
        this.notifications = Collections.emptyList();
        this.unreadCount = 0;
        notifyListeners();
    }

    private void notifyListeners() {
        for (SessionListener listener : listeners) {
            listener.onSessionChanged(this);
        }
    }
}
