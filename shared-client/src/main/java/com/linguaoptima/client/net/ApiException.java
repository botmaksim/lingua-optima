/**
 * @file ApiException.java
 * @brief Typed API exception carrying HTTP status codes, error identifiers, and diagnostic messages.
 */
package com.linguaoptima.client.net;

/**
 * @brief Runtime exception raised when REST communication or API responses fail.
 */
public class ApiException extends RuntimeException {
    private final int statusCode;
    private final String errorCode;

    /**
     * @brief Constructs an ApiException without an underlying cause.
     * @param statusCode HTTP status code (or 0 for transport/network failure).
     * @param errorCode Backend error code or classifier.
     * @param message Human-readable error explanation.
     */
    public ApiException(int statusCode, String errorCode, String message) {
        super(message);
        this.statusCode = statusCode;
        this.errorCode = errorCode;
    }

    /**
     * @brief Constructs an ApiException wrapping a root transport exception.
     * @param statusCode HTTP status code (typically 0 for I/O failure).
     * @param errorCode Classifier string such as NETWORK_ERROR.
     * @param message Human-readable error explanation.
     * @param cause Underlying exception.
     */
    public ApiException(int statusCode, String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
        this.errorCode = errorCode;
    }

    /**
     * @brief Returns HTTP status code, or 0 if request failed before receiving a status.
     * @return HTTP status code.
     */
    public int getStatusCode() {
        return statusCode;
    }

    /**
     * @brief Returns optional machine-readable error identifier.
     * @return Error code string or null.
     */
    public String getErrorCode() {
        return errorCode;
    }

    /**
     * @brief Returns true if request failed due to offline network or connection timeout.
     * @return True for transport/connectivity failures.
     */
    public boolean isNetworkError() {
        return statusCode == 0 || statusCode == 502 || statusCode == 504 || statusCode == 524;
    }

    /**
     * @brief Returns true when server rejected the session with HTTP 401.
     * @return True on 401 Unauthorized.
     */
    public boolean isUnauthorized() {
        return statusCode == 401;
    }
}
