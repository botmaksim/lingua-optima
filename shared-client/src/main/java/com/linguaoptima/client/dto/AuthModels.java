/**
 * @file AuthModels.java
 * @brief Shared authentication, user profile, and API error DTO contracts.
 */
package com.linguaoptima.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.linguaoptima.client.model.enums.AIProvider;
import com.linguaoptima.client.model.enums.CefrLevel;
import com.linguaoptima.client.model.enums.ClientEnums.Role;

import java.util.List;

/**
 * @brief Container class holding authentication request, response, and error transfer objects.
 */
public final class AuthModels {
    private AuthModels() {
    }

    /** @brief Authenticated user profile returned by /users/me and auth endpoints. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class UserProfile {
        public String id;
        public String email;
        public String fullName;
        public String originalFullName;
        public Role role;
        public CefrLevel cefrLevel;
        public String displayAlias;
        public int streakCount;
        public int freezeTokens;
        public String lastActiveDate;
        public String levelUpSuggestedAt;
        public String createdAt;
        public AIProvider preferredProvider;
        public String preferredModel;

        /**
         * @brief Resolves human-friendly display label preferring fullName over alias and email.
         * @return Best non-blank identifier for the user.
         */
        public String bestDisplayName() {
            if (fullName != null && !fullName.isBlank()) {
                return fullName;
            }
            if (displayAlias != null && !displayAlias.isBlank()) {
                return displayAlias;
            }
            return email != null ? email : "Learner";
        }
    }

    /** @brief Authentication token payload returned on login, registration, Google sign-in, and refresh. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TokenBundle {
        public String accessToken;
        public String tokenType;
        public long expiresIn;
        public UserProfile user;
    }

    /** @brief Login credential payload for POST /api/auth/login. */
    public static class LoginRequest {
        public String email;
        public String password;

        /** @brief Default constructor for serialization. */
        public LoginRequest() {
        }

        /**
         * @brief Constructs a login credential payload.
         * @param email User account email.
         * @param password Plaintext password.
         */
        public LoginRequest(String email, String password) {
            this.email = email;
            this.password = password;
        }
    }

    /** @brief Payload for POST /api/auth/send-verification-code and /forgot-password. */
    public static class EmailRequest {
        public String email;
        public String redirectUrl;

        /** @brief Default constructor for serialization. */
        public EmailRequest() {
        }

        /**
         * @brief Constructs an email payload.
         * @param email Target email address.
         */
        public EmailRequest(String email) {
            this.email = email;
        }
    }

    /** @brief Payload for POST /api/auth/register. */
    public static class RegisterRequest {
        public String email;
        public String password;
        public String fullName;
        public Role role;
        public CefrLevel cefrLevel;
        public String verificationCode;

        /** @brief Default constructor for serialization. */
        public RegisterRequest() {
        }
    }

    /** @brief Payload for POST /api/auth/google. */
    public static class GoogleAuthRequest {
        public String idToken;
        public Role role;

        /** @brief Default constructor for serialization. */
        public GoogleAuthRequest() {
        }
    }

    /** @brief Payload for POST /api/auth/reset-password. */
    public static class ResetPasswordRequest {
        public String email;
        public String code;
        public String newPassword;

        /** @brief Default constructor for serialization. */
        public ResetPasswordRequest() {
        }
    }

    /** @brief Payload for PUT /api/users/me. */
    public static class UpdateUserRequest {
        public String fullName;
        public String displayAlias;
        public CefrLevel cefrLevel;
        public Role role;
    }

    /** @brief Payload for PUT /api/users/me/password. */
    public static class ChangePasswordRequest {
        public String oldPassword;
        public String newPassword;
    }

    /** @brief Payload for PUT /api/users/{id}/name. */
    public static class UpdateStudentNameRequest {
        public String fullName;

        /** @brief Default constructor for serialization. */
        public UpdateStudentNameRequest() {
        }

        /**
         * @brief Constructs a student rename payload.
         * @param fullName New display name.
         */
        public UpdateStudentNameRequest(String fullName) {
            this.fullName = fullName;
        }
    }

    /** @brief Status confirmation response carrying message and normalized email. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AuthMessageResponse {
        public String message;
        public String email;
        public Boolean success;
    }

    /** @brief Standardized backend ErrorResponse DTO. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ApiError {
        public int status;
        public String message;
        public String errorCode;
        public String timestamp;
        public List<String> errors;
    }
}
