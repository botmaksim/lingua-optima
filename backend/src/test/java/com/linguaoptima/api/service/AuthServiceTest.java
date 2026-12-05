/**
 * @file AuthServiceTest.java
 * @brief Unit and slice test suite for AuthService.
 */
package com.linguaoptima.api.service;

import com.linguaoptima.api.domain.Subscription;
import com.linguaoptima.api.domain.User;
import com.linguaoptima.api.domain.enums.CefrLevel;
import com.linguaoptima.api.domain.enums.Role;
import com.linguaoptima.api.domain.enums.SubscriptionTier;
import com.linguaoptima.api.dto.request.ForgotPasswordRequest;
import com.linguaoptima.api.dto.request.GoogleAuthRequest;
import com.linguaoptima.api.dto.request.LoginRequest;
import com.linguaoptima.api.dto.request.RegisterRequest;
import com.linguaoptima.api.dto.request.ResetPasswordRequest;
import com.linguaoptima.api.dto.response.TokenResponse;
import com.linguaoptima.api.exception.QuotaExceededException;
import com.linguaoptima.api.exception.ResourceNotFoundException;
import com.linguaoptima.api.exception.UnauthorizedException;
import com.linguaoptima.api.repository.SubscriptionRepository;
import com.linguaoptima.api.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.client.RestClient;

import java.time.Duration;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * @brief Unit and slice test suite for AuthService.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private SubscriptionRepository subscriptionRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private EmailService emailService;

    private AuthService authService;

    private User sampleUser;

    @BeforeEach
    void setUp() {
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        authService = new AuthService(userRepository, subscriptionRepository, passwordEncoder, jwtService, stringRedisTemplate, emailService);

        sampleUser = User.builder()
            .id(UUID.randomUUID())
            .email("student@lingua.com")
            .fullName("John Doe")
            .passwordHash("encodedPass")
            .role(Role.STUDENT)
            .build();
    }

    /**
     * @brief Verifies unit test scenario: register student success.
     */
    @Test
    void testRegisterStudentSuccess() {
        when(valueOperations.get("verification_code:student@lingua.com")).thenReturn("123456");

        RegisterRequest req = RegisterRequest.builder()
            .email("student@lingua.com")
            .password("password123")
            .fullName("John Doe")
            .role(Role.STUDENT)
            .verificationCode("123456")
            .build();

        when(userRepository.existsByEmail(anyString())).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("encodedPass");
        when(userRepository.save(any(User.class))).thenReturn(sampleUser);
        when(jwtService.generateAccessToken(any(), any(), any())).thenReturn("access-token");
        when(jwtService.generateRefreshToken(any(), any())).thenReturn("refresh-token");

        TokenResponse response = authService.register(req);

        assertNotNull(response);
        assertEquals("access-token", response.getAccessToken());
        assertEquals("student@lingua.com", response.getUser().getEmail());
        verify(subscriptionRepository).save(argThat(sub -> sub.getTier() == SubscriptionTier.FREE));
        verify(stringRedisTemplate).delete("verification_code:student@lingua.com");
    }

    /**
     * @brief Verifies unit test scenario: register teacher success.
     */
    @Test
    void testRegisterTeacherSuccess() {
        when(valueOperations.get("verification_code:teacher@lingua.com")).thenReturn("654321");

        RegisterRequest req = RegisterRequest.builder()
            .email("teacher@lingua.com")
            .password("password123")
            .fullName("Jane Teacher")
            .role(Role.TEACHER)
            .cefrLevel(CefrLevel.C1)
            .verificationCode("654321")
            .build();

        User teacher = User.builder()
            .id(UUID.randomUUID())
            .email("teacher@lingua.com")
            .fullName("Jane Teacher")
            .role(Role.TEACHER)
            .build();

        when(userRepository.existsByEmail(anyString())).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("encodedPass");
        when(userRepository.save(any(User.class))).thenReturn(teacher);
        when(jwtService.generateAccessToken(any(), any(), any())).thenReturn("teacher-access");
        when(jwtService.generateRefreshToken(any(), any())).thenReturn("teacher-refresh");

        TokenResponse response = authService.register(req);

        assertNotNull(response);
        verify(subscriptionRepository).save(argThat(sub -> sub.getTier() == SubscriptionTier.EDUCATOR));
    }

    /**
     * @brief Verifies unit test scenario: register duplicate email throws.
     */
    @Test
    void testRegisterDuplicateEmailThrows() {
        RegisterRequest req = RegisterRequest.builder()
            .email("existing@lingua.com")
            .password("pass")
            .fullName("Name")
            .role(Role.STUDENT)
            .verificationCode("123456")
            .build();

        when(userRepository.existsByEmail("existing@lingua.com")).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> authService.register(req));
    }

    /**
     * @brief Verifies unit test scenario: register with missing verification code throws.
     */
    @Test
    void testRegisterMissingVerificationCodeThrows() {
        RegisterRequest req = RegisterRequest.builder()
            .email("new@lingua.com")
            .password("pass")
            .fullName("Name")
            .role(Role.STUDENT)
            .verificationCode("")
            .build();

        when(userRepository.existsByEmail("new@lingua.com")).thenReturn(false);
        assertThrows(IllegalArgumentException.class, () -> authService.register(req));
    }

    /**
     * @brief Verifies unit test scenario: register with invalid verification code throws BadCredentialsException.
     */
    @Test
    void testRegisterInvalidVerificationCodeThrows() {
        when(valueOperations.get("verification_code:wrong@lingua.com")).thenReturn("999999");
        RegisterRequest req = RegisterRequest.builder()
            .email("wrong@lingua.com")
            .password("pass")
            .fullName("Name")
            .role(Role.STUDENT)
            .verificationCode("111111")
            .build();

        when(userRepository.existsByEmail("wrong@lingua.com")).thenReturn(false);
        assertThrows(BadCredentialsException.class, () -> authService.register(req));
    }

    /**
     * @brief Verifies unit test scenario: register fallback in-memory cache verification success.
     */
    @Test
    void testRegisterFallbackCacheSuccess() {
        AuthService serviceWithoutRedis = new AuthService(userRepository, subscriptionRepository, passwordEncoder, jwtService, null, emailService);
        when(userRepository.existsByEmail("fallback@lingua.com")).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("encodedPass");
        when(userRepository.save(any(User.class))).thenReturn(sampleUser);
        when(jwtService.generateAccessToken(any(), any(), any())).thenReturn("access-token");
        when(jwtService.generateRefreshToken(any(), any())).thenReturn("refresh-token");

        serviceWithoutRedis.sendRegistrationVerificationCode("fallback@lingua.com");
        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendVerificationCode(eq("fallback@lingua.com"), codeCaptor.capture());

        RegisterRequest req = RegisterRequest.builder()
            .email("fallback@lingua.com")
            .password("password123")
            .fullName("John Doe")
            .role(Role.STUDENT)
            .verificationCode(codeCaptor.getValue())
            .build();

        TokenResponse response = serviceWithoutRedis.register(req);
        assertNotNull(response);
    }

    /**
     * @brief Verifies unit test scenario: fallback cache verification fails when wrong code is presented.
     */
    @Test
    void testRegisterFallbackCacheWrongCodeThrows() {
        AuthService serviceWithoutRedis = new AuthService(userRepository, subscriptionRepository, passwordEncoder, jwtService, null, emailService);
        when(userRepository.existsByEmail("wrong_fb@lingua.com")).thenReturn(false);

        serviceWithoutRedis.sendRegistrationVerificationCode("wrong_fb@lingua.com");

        RegisterRequest req = RegisterRequest.builder()
            .email("wrong_fb@lingua.com")
            .password("password123")
            .fullName("John Doe")
            .role(Role.STUDENT)
            .verificationCode("000000")
            .build();

        assertThrows(BadCredentialsException.class, () -> serviceWithoutRedis.register(req));
    }

    /**
     * @brief Verifies unit test scenario: register with null verification code throws IllegalArgumentException.
     */
    @Test
    void testRegisterNullVerificationCodeThrows() {
        RegisterRequest req = RegisterRequest.builder()
            .email("nullcode@lingua.com")
            .password("pass")
            .fullName("Name")
            .role(Role.STUDENT)
            .verificationCode(null)
            .build();

        when(userRepository.existsByEmail("nullcode@lingua.com")).thenReturn(false);
        assertThrows(IllegalArgumentException.class, () -> authService.register(req));
    }

    /**
     * @brief Verifies unit test scenario: Redis write exception during saveVerificationCode is handled gracefully.
     */
    @Test
    void testSaveVerificationCodeRedisWriteExceptionHandled() {
        when(userRepository.existsByEmail("save_err@lingua.com")).thenReturn(false);
        when(valueOperations.setIfAbsent(any(), any(), any())).thenReturn(true);
        doThrow(new RuntimeException("Redis write fail")).when(valueOperations).set(eq("verification_code:save_err@lingua.com"), anyString(), any());

        assertDoesNotThrow(() -> authService.sendRegistrationVerificationCode("save_err@lingua.com"));
        verify(emailService).sendVerificationCode(eq("save_err@lingua.com"), anyString());
    }

    /**
     * @brief Verifies unit test scenario: Redis read exception during verifyAndConsumeCode falls back to memory cache.
     */
    @Test
    void testVerifyAndConsumeCodeRedisReadExceptionHandled() {
        when(userRepository.existsByEmail("redis_read_err@lingua.com")).thenReturn(false);
        when(valueOperations.setIfAbsent(eq("rate_limit:redis_read_err@lingua.com:verification_send"), any(), any())).thenReturn(true);
        when(passwordEncoder.encode(anyString())).thenReturn("encodedPass");
        when(userRepository.save(any(User.class))).thenReturn(sampleUser);
        when(jwtService.generateAccessToken(any(), any(), any())).thenReturn("access-token");
        when(jwtService.generateRefreshToken(any(), any())).thenReturn("refresh-token");

        authService.sendRegistrationVerificationCode("redis_read_err@lingua.com");
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendVerificationCode(eq("redis_read_err@lingua.com"), captor.capture());

        when(valueOperations.get("verification_code:redis_read_err@lingua.com")).thenThrow(new RuntimeException("Redis read fail"));

        RegisterRequest req = RegisterRequest.builder()
            .email("redis_read_err@lingua.com")
            .password("password123")
            .fullName("John Doe")
            .role(Role.STUDENT)
            .verificationCode(captor.getValue())
            .build();

        TokenResponse response = authService.register(req);
        assertNotNull(response);
    }

    /**
     * @brief Verifies successful dispatch of registration verification code.
     */
    @Test
    void testSendRegistrationVerificationCodeSuccess() {
        when(userRepository.existsByEmail("valid@lingua.com")).thenReturn(false);
        when(valueOperations.setIfAbsent(eq("rate_limit:valid@lingua.com:verification_send"), any(), any())).thenReturn(true);

        assertDoesNotThrow(() -> authService.sendRegistrationVerificationCode("valid@lingua.com"));
        verify(emailService).sendVerificationCode(eq("valid@lingua.com"), anyString());
    }

    /**
     * @brief Verifies that sending verification code to null or empty email throws IllegalArgumentException.
     */
    @Test
    void testSendRegistrationVerificationCodeNullOrBlankThrows() {
        assertThrows(IllegalArgumentException.class, () -> authService.sendRegistrationVerificationCode(""));
        assertThrows(IllegalArgumentException.class, () -> authService.sendRegistrationVerificationCode(null));
    }

    /**
     * @brief Verifies that sending verification code for already registered email throws IllegalArgumentException.
     */
    @Test
    void testSendRegistrationVerificationCodeExistingEmailThrows() {
        when(userRepository.existsByEmail("existing@lingua.com")).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> authService.sendRegistrationVerificationCode("existing@lingua.com"));
    }

    /**
     * @brief Verifies that requesting verification codes too rapidly triggers rate limiting.
     */
    @Test
    void testSendRegistrationVerificationCodeRateLimitedThrows() {
        when(userRepository.existsByEmail("rate@lingua.com")).thenReturn(false);
        when(valueOperations.setIfAbsent(eq("rate_limit:rate@lingua.com:verification_send"), any(), any())).thenReturn(false);

        assertThrows(QuotaExceededException.class, () -> authService.sendRegistrationVerificationCode("rate@lingua.com"));
    }

    /**
     * @brief Verifies that Redis exceptions during verification code generation are gracefully handled.
     */
    @Test
    void testSendRegistrationVerificationCodeRedisExceptionHandled() {
        when(userRepository.existsByEmail("redisdown@lingua.com")).thenReturn(false);
        when(valueOperations.setIfAbsent(any(), any(), any())).thenThrow(new RuntimeException("Redis connection error"));

        assertDoesNotThrow(() -> authService.sendRegistrationVerificationCode("redisdown@lingua.com"));
        verify(emailService).sendVerificationCode(eq("redisdown@lingua.com"), anyString());
    }

    /**
     * @brief Verifies unit test scenario: login success.
     */
    @Test
    void testLoginSuccess() {
        LoginRequest req = LoginRequest.builder()
            .email("student@lingua.com")
            .password("password123")
            .build();

        when(userRepository.findByEmail("student@lingua.com")).thenReturn(Optional.of(sampleUser));
        when(passwordEncoder.matches("password123", "encodedPass")).thenReturn(true);
        when(jwtService.generateAccessToken(any(), any(), any())).thenReturn("token123");
        when(jwtService.generateRefreshToken(any(), any())).thenReturn("ref123");

        TokenResponse res = authService.login(req);
        assertNotNull(res);
        assertEquals("token123", res.getAccessToken());
    }

    /**
     * @brief Verifies unit test scenario: login bad password throws.
     */
    @Test
    void testLoginBadPasswordThrows() {
        LoginRequest req = LoginRequest.builder()
            .email("student@lingua.com")
            .password("wrong")
            .build();

        when(userRepository.findByEmail("student@lingua.com")).thenReturn(Optional.of(sampleUser));
        when(passwordEncoder.matches("wrong", "encodedPass")).thenReturn(false);

        assertThrows(BadCredentialsException.class, () -> authService.login(req));
    }

    /**
     * @brief Verifies unit test scenario: login user not found throws.
     */
    @Test
    void testLoginUserNotFoundThrows() {
        LoginRequest req = LoginRequest.builder()
            .email("unknown@lingua.com")
            .password("wrong")
            .build();

        when(userRepository.findByEmail("unknown@lingua.com")).thenReturn(Optional.empty());
        assertThrows(BadCredentialsException.class, () -> authService.login(req));
    }

    /**
     * @brief Verifies unit test scenario: login rate limit exceeded.
     */
    @Test
    void testLoginRateLimitExceeded() {
        LoginRequest req = LoginRequest.builder().email("rate@lingua.com").password("pwd").build();
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment("rate_limit:rate@lingua.com:auth")).thenReturn(15L);

        assertThrows(QuotaExceededException.class, () -> authService.login(req));
    }

    /**
     * @brief Verifies unit test scenario: Google OAuth2 login for existing user and new student/teacher accounts.
     */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void testGoogleLoginExistingAndNewUsers() {
        RestClient mockClient = mock(RestClient.class);
        RestClient.RequestHeadersUriSpec uriSpec = mock(RestClient.RequestHeadersUriSpec.class);
        RestClient.RequestHeadersSpec headersSpec = mock(RestClient.RequestHeadersSpec.class);
        RestClient.ResponseSpec responseSpec = mock(RestClient.ResponseSpec.class);

        when(mockClient.get()).thenReturn(uriSpec);
        when(uriSpec.uri(anyString(), any(Object[].class))).thenReturn(headersSpec);
        when(headersSpec.retrieve()).thenReturn(responseSpec);

        authService.setGoogleRestClient(mockClient);
        authService.setGoogleClientId("my-google-client-id");

        when(responseSpec.body(Map.class)).thenReturn(Map.of(
            "email", "student@lingua.com",
            "email_verified", "true",
            "aud", "my-google-client-id",
            "name", "John Doe"
        ));
        when(userRepository.findByEmail("student@lingua.com")).thenReturn(Optional.of(sampleUser));
        when(jwtService.generateAccessToken(any(), any(), any())).thenReturn("google-access");
        when(jwtService.generateRefreshToken(any(), any())).thenReturn("google-refresh");

        TokenResponse existingRes = authService.googleLogin(GoogleAuthRequest.builder().idToken("valid-id-token").build());
        assertEquals("google-access", existingRes.getAccessToken());

        when(responseSpec.body(Map.class)).thenReturn(Map.of(
            "email", "newstudent@lingua.com",
            "email_verified", "true",
            "aud", "my-google-client-id",
            "name", "New Student"
        ));
        when(userRepository.findByEmail("newstudent@lingua.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("randomHash");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });

        TokenResponse newStudentRes = authService.googleLogin(GoogleAuthRequest.builder().idToken("valid-id-token-2").build());
        assertEquals("newstudent@lingua.com", newStudentRes.getUser().getEmail());

        when(responseSpec.body(Map.class)).thenReturn(Map.of(
            "email", "newteacher@lingua.com",
            "email_verified", "true",
            "aud", "my-google-client-id"
        ));
        when(userRepository.findByEmail("newteacher@lingua.com")).thenReturn(Optional.empty());

        TokenResponse newTeacherRes = authService.googleLogin(
            GoogleAuthRequest.builder().idToken("valid-id-token-3").role(Role.TEACHER).build()
        );
        assertEquals(Role.TEACHER, newTeacherRes.getUser().getRole());
    }

    /**
     * @brief Verifies unit test scenario: Google OAuth2 invalid token, unverified email, and audience mismatch errors.
     */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void testGoogleLoginValidationErrors() {
        assertThrows(UnauthorizedException.class, () -> authService.googleLogin(null));
        assertThrows(UnauthorizedException.class, () -> authService.googleLogin(GoogleAuthRequest.builder().idToken(" ").build()));

        RestClient mockClient = mock(RestClient.class);
        RestClient.RequestHeadersUriSpec uriSpec = mock(RestClient.RequestHeadersUriSpec.class);
        RestClient.RequestHeadersSpec headersSpec = mock(RestClient.RequestHeadersSpec.class);
        RestClient.ResponseSpec responseSpec = mock(RestClient.ResponseSpec.class);

        when(mockClient.get()).thenReturn(uriSpec);
        when(uriSpec.uri(anyString(), any(Object[].class))).thenReturn(headersSpec);
        when(headersSpec.retrieve()).thenReturn(responseSpec);
        authService.setGoogleRestClient(mockClient);

        when(responseSpec.body(Map.class)).thenThrow(new RuntimeException("HTTP 400"));
        assertThrows(UnauthorizedException.class, () ->
            authService.googleLogin(GoogleAuthRequest.builder().idToken("bad-token").build())
        );

        reset(responseSpec);
        when(responseSpec.body(Map.class)).thenReturn(Map.of("email", ""));
        assertThrows(UnauthorizedException.class, () ->
            authService.googleLogin(GoogleAuthRequest.builder().idToken("no-email-token").build())
        );

        when(responseSpec.body(Map.class)).thenReturn(Map.of("email", "a@b.com", "email_verified", "false"));
        assertThrows(UnauthorizedException.class, () ->
            authService.googleLogin(GoogleAuthRequest.builder().idToken("unverified-token").build())
        );

        authService.setGoogleClientId("expected-client-id");
        when(responseSpec.body(Map.class)).thenReturn(Map.of("email", "a@b.com", "email_verified", "true", "aud", "wrong-aud"));
        assertThrows(UnauthorizedException.class, () ->
            authService.googleLogin(GoogleAuthRequest.builder().idToken("wrong-aud-token").build())
        );
    }

    /**
     * @brief Verifies unit test scenario: refresh token success.
     */
    @Test
    void testRefreshTokenSuccess() {
        String ref = "valid-refresh";
        UUID uid = sampleUser.getId();

        when(jwtService.isTokenValid(ref)).thenReturn(true);
        when(jwtService.extractUserId(ref)).thenReturn(uid);
        when(jwtService.extractEmail(ref)).thenReturn(sampleUser.getEmail());
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenReturn(uid.toString());
        when(userRepository.findById(uid)).thenReturn(Optional.of(sampleUser));
        when(jwtService.generateAccessToken(any(), any(), any())).thenReturn("new-access");

        TokenResponse tokenResponse = authService.refreshToken(ref);
        assertNotNull(tokenResponse);
        assertEquals("new-access", tokenResponse.getAccessToken());
    }

    /**
     * @brief Verifies unit test scenario: refresh token invalid throws.
     */
    @Test
    void testRefreshTokenInvalidThrows() {
        when(jwtService.isTokenValid("bad-token")).thenReturn(false);
        assertThrows(UnauthorizedException.class, () -> authService.refreshToken("bad-token"));
    }

    /**
     * @brief Verifies unit test scenario: refresh token revoked in redis throws.
     */
    @Test
    void testRefreshTokenRevokedInRedisThrows() {
        String ref = "revoked-token";
        when(jwtService.isTokenValid(ref)).thenReturn(true);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenReturn(null);

        assertThrows(UnauthorizedException.class, () -> authService.refreshToken(ref));
    }

    /**
     * @brief Verifies unit test scenario: logout.
     */
    @Test
    void testLogout() {
        authService.logout("refresh-to-delete");
        verify(stringRedisTemplate).delete(anyString());
    }

    /**
     * @brief Verifies unit test scenario: logout all.
     */
    @Test
    void testLogoutAll() {
        String prefix = "refresh_tokens:" + sampleUser.getId() + ":";
        when(stringRedisTemplate.keys(prefix + "*"))
            .thenReturn(Set.of(prefix + "hash1", prefix + "hash2"));
        when(valueOperations.increment(anyString())).thenReturn(1L);

        authService.logoutAll(sampleUser);
        verify(stringRedisTemplate).delete(any(Set.class));
    }

    /**
     * @brief Verifies unit test scenario: forgot password.
     */
    @Test
    void testForgotPassword() {
        when(userRepository.findByEmail("student@lingua.com")).thenReturn(Optional.of(sampleUser));
        assertDoesNotThrow(() -> authService.forgotPassword(ForgotPasswordRequest.builder().email("student@lingua.com").build()));

        when(userRepository.findByEmail("none@lingua.com")).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> authService.forgotPassword(ForgotPasswordRequest.builder().email("none@lingua.com").build()));
    }

    /**
     * @brief Verifies unit test scenario: reset password success and validation branches.
     */
    @Test
    void testResetPasswordSuccess() {
        when(userRepository.findByEmail("student@lingua.com")).thenReturn(Optional.of(sampleUser));
        when(valueOperations.get("password_reset_code:student@lingua.com")).thenReturn("123456");
        when(passwordEncoder.encode("newSecretPass")).thenReturn("encodedNewSecret");

        ResetPasswordRequest request = ResetPasswordRequest.builder()
            .email("student@lingua.com")
            .code("123456")
            .newPassword("newSecretPass")
            .build();

        assertDoesNotThrow(() -> authService.resetPassword(request));
        assertEquals("encodedNewSecret", sampleUser.getPasswordHash());
        verify(userRepository).save(sampleUser);
        verify(stringRedisTemplate).delete("password_reset_code:student@lingua.com");
    }

    @Test
    void testResetPasswordInvalidCode() {
        when(userRepository.findByEmail("student@lingua.com")).thenReturn(Optional.of(sampleUser));
        when(valueOperations.get("password_reset_code:student@lingua.com")).thenReturn("654321");

        ResetPasswordRequest request = ResetPasswordRequest.builder()
            .email("student@lingua.com")
            .code("000000")
            .newPassword("newSecretPass")
            .build();

        assertThrows(IllegalArgumentException.class, () -> authService.resetPassword(request));
    }

    @Test
    void testResetPasswordShortPassword() {
        ResetPasswordRequest request = ResetPasswordRequest.builder()
            .email("student@lingua.com")
            .code("123456")
            .newPassword("123")
            .build();

        assertThrows(IllegalArgumentException.class, () -> authService.resetPassword(request));
    }

    @Test
    void testResetPasswordUserNotFound() {
        when(userRepository.findByEmail("missing@lingua.com")).thenReturn(Optional.empty());

        ResetPasswordRequest request = ResetPasswordRequest.builder()
            .email("missing@lingua.com")
            .code("123456")
            .newPassword("newSecretPass")
            .build();

        assertThrows(IllegalArgumentException.class, () -> authService.resetPassword(request));
    }

    @Test
    void testForgotPassword_ValidationAndRateLimit() {
        assertThrows(IllegalArgumentException.class, () -> authService.forgotPassword(ForgotPasswordRequest.builder().email(null).build()));
        assertThrows(IllegalArgumentException.class, () -> authService.forgotPassword(ForgotPasswordRequest.builder().email("   ").build()));

        when(userRepository.findByEmail("student@lingua.com")).thenReturn(Optional.of(sampleUser));
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);
        assertThrows(QuotaExceededException.class, () -> authService.forgotPassword(ForgotPasswordRequest.builder().email("student@lingua.com").build()));
    }

    @Test
    void testForgotPasswordAndReset_FallbackMemoryAndRedisExceptions() {
        AuthService noRedisAuth = new AuthService(userRepository, subscriptionRepository, passwordEncoder, jwtService, null, emailService);
        when(userRepository.findByEmail("student@lingua.com")).thenReturn(Optional.of(sampleUser));
        when(passwordEncoder.encode("newSecretPass")).thenReturn("encodedNewSecret");

        // Request code with no Redis (uses in-memory fallback)
        noRedisAuth.forgotPassword(ForgotPasswordRequest.builder().email("student@lingua.com").build());
        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendPasswordResetCode(eq("student@lingua.com"), codeCaptor.capture());
        String sentCode = codeCaptor.getValue();

        // Reset password with in-memory fallback
        ResetPasswordRequest resetReq = ResetPasswordRequest.builder()
            .email("student@lingua.com")
            .code(sentCode)
            .newPassword("newSecretPass")
            .build();
        assertDoesNotThrow(() -> noRedisAuth.resetPassword(resetReq));

        // Test validation branches on resetPassword
        assertThrows(IllegalArgumentException.class, () -> noRedisAuth.resetPassword(ResetPasswordRequest.builder().email("").code("123456").newPassword("pass123").build()));
        assertThrows(IllegalArgumentException.class, () -> noRedisAuth.resetPassword(ResetPasswordRequest.builder().email(null).code("123456").newPassword("pass123").build()));
        assertThrows(IllegalArgumentException.class, () -> noRedisAuth.resetPassword(ResetPasswordRequest.builder().email("student@lingua.com").code("").newPassword("pass123").build()));
        assertThrows(IllegalArgumentException.class, () -> noRedisAuth.resetPassword(ResetPasswordRequest.builder().email("student@lingua.com").code(null).newPassword("pass123").build()));

        // Test Redis exception swallowed gracefully during rate check, save, and verify
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenThrow(new RuntimeException("Redis down"));
        doThrow(new RuntimeException("Redis save down")).when(valueOperations).set(anyString(), anyString(), any(Duration.class));
        assertDoesNotThrow(() -> authService.forgotPassword(ForgotPasswordRequest.builder().email("student@lingua.com").build()));

        when(valueOperations.get(anyString())).thenThrow(new RuntimeException("Redis get down"));
        // Code still in in-memory fallback
        ArgumentCaptor<String> codeCaptor2 = ArgumentCaptor.forClass(String.class);
        verify(emailService, atLeastOnce()).sendPasswordResetCode(eq("student@lingua.com"), codeCaptor2.capture());
        ResetPasswordRequest redisDownReq = ResetPasswordRequest.builder()
            .email("student@lingua.com")
            .code(codeCaptor2.getValue())
            .newPassword("newSecretPass")
            .build();
        assertDoesNotThrow(() -> authService.resetPassword(redisDownReq));
    }

    /**
     * @brief Verifies unit test scenario: Redis null, rate-limit first attempt, Redis exceptions, and missing user on refresh.
     */
    @Test
    void testRedisNullAndErrorBranches() {
        AuthService noRedisAuth = new AuthService(userRepository, subscriptionRepository, passwordEncoder, jwtService, null, emailService);
        when(userRepository.existsByEmail(anyString())).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("encodedPass");
        when(userRepository.save(any(User.class))).thenReturn(sampleUser);
        when(jwtService.generateAccessToken(any(), any(), any())).thenReturn("acc");
        when(jwtService.generateRefreshToken(any(), any())).thenReturn("ref");

        noRedisAuth.sendRegistrationVerificationCode("norole@lingua.com");
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(emailService, atLeastOnce()).sendVerificationCode(eq("norole@lingua.com"), captor.capture());

        TokenResponse regNoRole = noRedisAuth.register(
            RegisterRequest.builder().email("norole@lingua.com").password("pass123").fullName("No Role").role(null).verificationCode(captor.getValue()).build()
        );
        assertNotNull(regNoRole);

        when(userRepository.findByEmail("student@lingua.com")).thenReturn(Optional.of(sampleUser));
        when(passwordEncoder.matches("password123", "encodedPass")).thenReturn(true);
        assertNotNull(noRedisAuth.login(LoginRequest.builder().email("student@lingua.com").password("password123").build()));

        when(valueOperations.increment("rate_limit:student@lingua.com:auth")).thenReturn(1L);
        doThrow(new RuntimeException("Redis write fail")).when(valueOperations).set(anyString(), anyString(), any());
        assertNotNull(authService.login(LoginRequest.builder().email("student@lingua.com").password("password123").build()));

        when(valueOperations.increment("rate_limit:student@lingua.com:auth")).thenThrow(new RuntimeException("Redis down"));
        assertNotNull(authService.login(LoginRequest.builder().email("student@lingua.com").password("password123").build()));

        String ref = "valid-ref-missing-user";
        UUID missingUid = UUID.randomUUID();
        when(jwtService.isTokenValid(ref)).thenReturn(true);
        when(jwtService.extractUserId(ref)).thenReturn(missingUid);
        when(valueOperations.get(anyString())).thenReturn(missingUid.toString());
        when(userRepository.findById(missingUid)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> authService.refreshToken(ref));

        assertThrows(UnauthorizedException.class, () -> authService.refreshToken(null));
        when(jwtService.isTokenValid("no-redis-ref")).thenReturn(true);
        when(jwtService.extractUserId("no-redis-ref")).thenReturn(sampleUser.getId());
        when(userRepository.findById(sampleUser.getId())).thenReturn(Optional.of(sampleUser));
        assertNotNull(noRedisAuth.refreshToken("no-redis-ref"));

        authService.logout(null);
        noRedisAuth.logout("tok");
        noRedisAuth.logoutAll(sampleUser);
        authService.logoutAll(null);

        String prefix = "refresh_tokens:" + sampleUser.getId() + ":";
        when(stringRedisTemplate.keys(prefix + "*")).thenReturn(null);
        authService.logoutAll(sampleUser);
        when(stringRedisTemplate.keys(prefix + "*")).thenReturn(Set.of());
        authService.logoutAll(sampleUser);
        when(stringRedisTemplate.keys(prefix + "*")).thenReturn(Set.of("unrelated_key"));
        authService.logoutAll(sampleUser);

        doReturn(null).when(valueOperations).increment("rate_limit:student@lingua.com:auth");
        assertNotNull(authService.login(LoginRequest.builder().email("student@lingua.com").password("password123").build()));

        String fallbackHash = org.springframework.test.util.ReflectionTestUtils.invokeMethod(authService, "hashToken", (Object) null);
        assertEquals("0", fallbackHash);
    }

    /**
     * @brief Verifies non-obvious Google OAuth2 claim edge cases: null body, missing email, missing aud, blank clientId, and blank display name fallback.
     */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void testGoogleLoginClaimEdgeCases() {
        assertThrows(UnauthorizedException.class, () ->
            authService.googleLogin(GoogleAuthRequest.builder().idToken(null).build())
        );

        RestClient mockClient = mock(RestClient.class);
        RestClient.RequestHeadersUriSpec uriSpec = mock(RestClient.RequestHeadersUriSpec.class);
        RestClient.RequestHeadersSpec headersSpec = mock(RestClient.RequestHeadersSpec.class);
        RestClient.ResponseSpec responseSpec = mock(RestClient.ResponseSpec.class);

        when(mockClient.get()).thenReturn(uriSpec);
        when(uriSpec.uri(anyString(), any(Object[].class))).thenReturn(headersSpec);
        when(headersSpec.retrieve()).thenReturn(responseSpec);
        authService.setGoogleRestClient(mockClient);

        when(responseSpec.body(Map.class)).thenReturn(null);
        assertThrows(UnauthorizedException.class, () ->
            authService.googleLogin(GoogleAuthRequest.builder().idToken("null-body").build())
        );

        when(responseSpec.body(Map.class)).thenReturn(Map.of("sub", "123"));
        assertThrows(UnauthorizedException.class, () ->
            authService.googleLogin(GoogleAuthRequest.builder().idToken("missing-email").build())
        );

        authService.setGoogleClientId("expected-aud");
        when(responseSpec.body(Map.class)).thenReturn(Map.of("email", "user@lingua.com"));
        assertThrows(UnauthorizedException.class, () ->
            authService.googleLogin(GoogleAuthRequest.builder().idToken("missing-aud").build())
        );

        authService.setGoogleClientId("   ");
        when(responseSpec.body(Map.class)).thenReturn(Map.of("email", "blankname@lingua.com", "name", "   "));
        when(userRepository.findByEmail("blankname@lingua.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("hash");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });
        when(jwtService.generateAccessToken(any(), any(), any())).thenReturn("acc");
        when(jwtService.generateRefreshToken(any(), any())).thenReturn("ref");

        TokenResponse res = authService.googleLogin(GoogleAuthRequest.builder().idToken("blank-name-token").build());
        assertEquals("blankname", res.getUser().getFullName());

        authService.setGoogleClientId(null);
        TokenResponse nullClientRes = authService.googleLogin(GoogleAuthRequest.builder().idToken("null-client-id-token").build());
        assertNotNull(nullClientRes);

        when(responseSpec.body(Map.class)).thenReturn(Map.of("email", "newgoogleadmin@lingua.com", "name", "Admin Try"));
        when(userRepository.findByEmail("newgoogleadmin@lingua.com")).thenReturn(Optional.empty());
        assertThrows(com.linguaoptima.api.exception.ForbiddenException.class, () ->
            authService.googleLogin(GoogleAuthRequest.builder().idToken("google-tok").role(Role.ADMIN).build())
        );
    }

    @Test
    void testRegister_RejectsAdminRole() {
        when(userRepository.existsByEmail("hacker@lingua.com")).thenReturn(false);
        when(valueOperations.get("verification_code:hacker@lingua.com")).thenReturn("123456");

        RegisterRequest adminReg = RegisterRequest.builder()
            .email("hacker@lingua.com")
            .password("password123")
            .fullName("Hacker")
            .role(Role.ADMIN)
            .verificationCode("123456")
            .build();

        assertThrows(com.linguaoptima.api.exception.ForbiddenException.class, () -> authService.register(adminReg));
    }
}


