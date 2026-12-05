/**
 * @file useSSE.ts
 * @brief Custom React hook managing real-time Server-Sent Events (SSE) notification connection and automatic reconnection.
 */

import { useEffect } from 'react';
import { useAuthStore } from '../store/authStore';
import { useNotificationStore } from '../store/notificationStore';
import { notificationApi } from '../api/notificationApi';
import { authApi } from '../api/authApi';

/**
 * @brief React hook subscribing to real-time notification push events when authenticated.
 */
export const useSSE = () => {
  const { isAuthenticated } = useAuthStore();
  const { addNotification } = useNotificationStore();

  useEffect(() => {
    if (!isAuthenticated) return;

    let eventSource: EventSource | null = null;
    let reconnectTimeout: ReturnType<typeof setTimeout> | null = null;
    let cancelled = false;

    const connect = () => {
      if (cancelled || !useAuthStore.getState().isAuthenticated) {
        return;
      }
      eventSource = notificationApi.connectSSE(
        (notification) => {
          addNotification(notification);
        },
        async () => {
          if (eventSource) {
            eventSource.close();
          }
          if (cancelled) {
            return;
          }
          try {
            await authApi.refreshToken();
          } catch (err: any) {
            // Stop reconnect loop on explicit auth rejection or logout; only retry transient network failures
            const status = err?.response?.status;
            if (!useAuthStore.getState().isAuthenticated || status === 401 || status === 403) {
              return;
            }
          }
          if (!cancelled && useAuthStore.getState().isAuthenticated) {
            reconnectTimeout = setTimeout(connect, 5000);
          }
        }
      );
    };

    connect();

    return () => {
      cancelled = true;
      if (eventSource) eventSource.close();
      if (reconnectTimeout) clearTimeout(reconnectTimeout);
    };
  }, [isAuthenticated, addNotification]);
};
