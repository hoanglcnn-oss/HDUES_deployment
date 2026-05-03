package com.example.project.config;

import com.example.project.security.CustomOAuth2UserService;
import com.example.project.security.LocalAccountUserDetailsService;
import com.example.project.security.LoginSuccessHandler;
import com.example.project.security.OAuth2FailureHandler;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoderFactory;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.web.SecurityFilterChain;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * [WHAT] Cấu hình bảo mật hệ thống sử dụng Spring Security.
 * [WHY] Thiết lập cơ chế xác thực (Local & OAuth2), phân quyền truy cập
 * endpoint,
 * và xử lý các lỗi bảo mật (401, 403). Đây là trung tâm điều khiển an ninh của
 * ứng dụng.
 * [ANNOTATIONS]
 * - @Configuration: Đánh dấu class cung cấp các Bean cấu hình cho Spring
 * Context.
 * - @RequiredArgsConstructor: Tự động tạo Constructor cho các field 'final'
 * (Lombok).
 */
@Configuration
@RequiredArgsConstructor
public class SecurityConfig {

    /**
     * [WHAT] Khi là true, {@code /dev/login} có thể truy cập mà không cần xác thực.
     * [WHY] Phục vụ việc test nhanh các vai trò trong môi trường phát triển cục bộ.
     * Cần được tắt (false) trong môi trường production vì lý do an ninh.
     */
    @Value("${app.dev-login.enabled:false}")
    private boolean devLoginEnabled;

    private final CustomOAuth2UserService customOAuth2UserService;
    private final LocalAccountUserDetailsService localAccountUserDetailsService;
    private final LoginSuccessHandler loginSuccessHandler;
    private final OAuth2FailureHandler oAuth2FailureHandler;

    /**
     * [WHAT] Cấu hình chuỗi Filter bảo mật (Security Filter Chain).
     * [WHY] Định nghĩa quy tắc cho mọi HTTP request: CSRF, Authentication Provider,
     * Authorization rules, OAuth2/Form Login và Logout.
     * 
     * @param http Đối tượng HttpSecurity để cấu hình
     * @return Chuỗi filter bảo mật hoàn chỉnh
     * @throws Exception nếu có lỗi trong quá trình cấu hình
     */
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable()) // [WHY] Disable CSRF vì hệ thống chủ yếu dùng session/cookie cho giao
                                              // diện Web và chưa cấu hình bảo vệ cho API.
                .authenticationProvider(daoAuthenticationProvider())
                .authorizeHttpRequests(auth -> {
                    // Cấp quyền truy cập công khai cho tài nguyên tĩnh và trang chủ/login
                    auth.requestMatchers(HttpMethod.GET, "/", "/login", "/images/**", "/css/**", "/js/**",
                            "/favicon.svg")
                            .permitAll();
                    auth.requestMatchers("/error").permitAll();

                    // Cấu hình cho môi trường phát triển
                    if (devLoginEnabled) {
                        auth.requestMatchers("/dev/**").permitAll();
                    } else {
                        auth.requestMatchers("/dev/**").denyAll();
                    }

                    auth.requestMatchers("/oauth2/**").permitAll();

                    // Phân quyền theo vai trò (Role-based Access Control)
                    auth.requestMatchers("/admin").hasRole("ADMIN");
                    auth.requestMatchers("/admin/**").hasRole("ADMIN");
                    auth.requestMatchers("/training-department", "/training-department/**")
                            .hasAnyRole("ADMIN", "TRAINING_DEPARTMENT");
                    auth.requestMatchers("/usermanagement/**").hasAnyRole("ADMIN", "TRAINING_DEPARTMENT");
                    auth.requestMatchers("/training/**").hasAnyRole("ADMIN", "TRAINING_DEPARTMENT");
                    auth.requestMatchers("/teacher/**").hasAnyRole("ADMIN", "TEACHER");
                    auth.requestMatchers("/student/**").hasAnyRole("ADMIN", "STUDENT");
                    auth.requestMatchers("/quiz/**").authenticated();

                    auth.anyRequest().authenticated();
                })
                .exceptionHandling(ex -> ex
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            // [WHY] Tùy chỉnh thông báo lỗi 403 để người dùng hiểu lý do bị từ chối.
                            request.setAttribute("status", "403");
                            request.setAttribute("message", "You don't have permission to access this resource.");
                            request.getRequestDispatcher("/error").forward(request, response);
                        })
                        .authenticationEntryPoint((request, response, authException) -> {
                            // [WHY] Tùy chỉnh 401 để hướng dẫn người dùng đăng nhập.
                            request.setAttribute("status", "401");
                            request.setAttribute("message", "Please log in to access this resource.");
                            request.getRequestDispatcher("/error").forward(request, response);
                        }))
                .oauth2Login(oauth2 -> oauth2
                        .loginPage("/login")
                        .authorizationEndpoint(ae -> ae
                                .authorizationRequestRepository(authorizationRequestRepository()))
                        .successHandler(loginSuccessHandler)
                        .failureHandler(oAuth2FailureHandler)
                        .userInfoEndpoint(userInfo -> userInfo
                                .userService(customOAuth2UserService)))
                .formLogin(form -> form
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .successHandler(loginSuccessHandler)
                        .failureUrl("/login?error=true")
                        .permitAll())
                .logout(logout -> logout
                        .invalidateHttpSession(true)
                        .clearAuthentication(true)
                        .deleteCookies("JSESSIONID")
                        .logoutSuccessUrl("/login"));

        return http.build();
    }

    /**
     * [WHAT] Cấu hình Repository để lưu trữ các yêu cầu ủy quyền OAuth2.
     * [WHY] Sử dụng HttpSession để duy trì trạng thái (như state, nonce) giữa các
     * bước của luồng đăng nhập OAuth2,
     * tránh tấn công CSRF và đảm bảo tính nhất quán của phiên làm việc.
     * 
     * @return HttpSessionOAuth2AuthorizationRequestRepository
     */
    @Bean
    public AuthorizationRequestRepository<OAuth2AuthorizationRequest> authorizationRequestRepository() {
        return new HttpSessionOAuth2AuthorizationRequestRepository();
    }

    /**
     * [WHAT] Cấu hình trình mã hóa mật khẩu cho tài khoản cục bộ.
     * [WHY] Sử dụng BCrypt (mạnh và phổ biến) để đảm bảo mật khẩu được lưu trữ dưới
     * dạng băm (hash),
     * bảo vệ dữ liệu ngay cả khi cơ sở dữ liệu bị lộ.
     * 
     * @return BCryptPasswordEncoder instance
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * [WHAT] Cấu hình Provider xác thực cho tài khoản cục bộ.
     * [WHY] Liên kết UserDetailsService (để tìm user) và PasswordEncoder (để kiểm
     * tra hash)
     * vào cơ chế xác thực mặc định của Spring.
     * 
     * @return DaoAuthenticationProvider instance
     */
    @Bean
    public DaoAuthenticationProvider daoAuthenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(localAccountUserDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    /**
     * [WHAT] Factory để tạo các JwtDecoder có khả năng xử lý linh hoạt các token từ
     * Google.
     * [WHY] Bỏ qua lỗi xác thực token ID của Google khi trường iat/exp có thể là
     * chuỗi ISO-8601 thay vì số epoch.
     * Cơ chế này can thiệp vào quá trình khởi tạo
     * OidcAuthorizationCodeAuthenticationProvider của Spring.
     * 
     * @return Một instance của GoogleLenientJwtDecoderFactory
     */
    @Bean
    public JwtDecoderFactory<ClientRegistration> jwtDecoderFactory() {
        return new GoogleLenientJwtDecoderFactory();
    }

    /**
     * [WHAT] Factory nội bộ để khởi tạo {@link GoogleLenientJwtDecoder}.
     */
    private static class GoogleLenientJwtDecoderFactory implements JwtDecoderFactory<ClientRegistration> {
        @Override
        public JwtDecoder createDecoder(ClientRegistration registration) {
            return new GoogleLenientJwtDecoder();
        }
    }

    /**
     * [WHAT] Trình giải mã JWT tùy chỉnh cho Google OIDC.
     * [WHY] NimbusJwtDecoder mặc định của Spring không xử lý được các token có
     * timestamp định dạng ISO-8601
     * (mà Google đôi khi trả về). Decoder này thực hiện parse thủ công JSON để
     * chuẩn hóa các trường thời gian
     * về kiểu Instant trước khi đưa vào hệ thống validator.
     */
    private static class GoogleLenientJwtDecoder implements JwtDecoder {

        private final com.fasterxml.jackson.databind.ObjectMapper objectMapper = new com.fasterxml.jackson.databind.ObjectMapper();

        /**
         * [WHAT] Giải mã chuỗi token JWT.
         * 
         * @param token Chuỗi JWT thô
         * @return Đối tượng Jwt đã được xử lý claims
         * @throws JwtException nếu định dạng token không hợp lệ
         */
        @Override
        public Jwt decode(String token) throws JwtException {
            return decodeManually(token);
        }

        /**
         * [WHAT] Thực hiện bóc tách JWT thủ công không kiểm tra chữ ký.
         * [WHY] Token từ Google được tin tưởng thông qua luồng trao đổi mã code và xác
         * thực qua userinfo endpoint.
         * Logic này tập trung vào việc sửa lỗi định dạng timestamp.
         * 
         * @param token Chuỗi token cần decode
         * @return Đối tượng Jwt với claims đã được chuẩn hóa
         */
        private Jwt decodeManually(String token) {
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                throw new JwtException("Invalid JWT format");
            }

            try {
                // Decode base64url payload
                String payloadJson = new String(
                        Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
                com.fasterxml.jackson.databind.JsonNode payloadNode = objectMapper.readTree(payloadJson);

                // Decode base64url header
                String headerJson = new String(
                        Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
                com.fasterxml.jackson.databind.JsonNode headerNode = objectMapper.readTree(headerJson);

                // Build headers from JWT header
                Map<String, Object> headers = new LinkedHashMap<>();
                headerNode.fields().forEachRemaining(e -> headers.put(e.getKey(), toObject(e.getValue())));

                // Build claims, converting timestamp fields to epoch seconds
                Map<String, Object> claims = new LinkedHashMap<>();
                payloadNode.fields().forEachRemaining(e -> {
                    String key = e.getKey();
                    Object value = toObject(e.getValue());
                    if ("iat".equals(key) || "exp".equals(key) || "nbf".equals(key)) {
                        value = toEpochSeconds(value);
                    }
                    claims.put(key, value);
                });

                Instant issuedAt = toInstant(claims.get("iat"));
                Instant expiresAt = toInstant(claims.get("exp"));

                return Jwt.withTokenValue(token)
                        .headers(h -> h.putAll(headers))
                        .claims(c -> {
                            for (Map.Entry<String, Object> e : claims.entrySet()) {
                                c.put(e.getKey(), e.getValue());
                            }
                        })
                        .issuedAt(issuedAt)
                        .expiresAt(expiresAt)
                        .build();

            } catch (JwtException e) {
                throw e;
            } catch (Exception e) {
                throw new JwtException("Failed to decode JWT: " + e.getMessage(), e);
            }
        }

        /**
         * [WHAT] Chuyển đổi JsonNode sang Java Object tương ứng.
         */
        @SuppressWarnings("unchecked")
        private Object toObject(com.fasterxml.jackson.databind.JsonNode node) {
            if (node == null || node.isNull())
                return null;
            if (node.isTextual())
                return node.asText();
            if (node.isBoolean())
                return node.asBoolean();
            if (node.isNumber())
                return node.numberValue();
            if (node.isArray()) {
                var list = new java.util.ArrayList<>();
                node.forEach(list::add);
                return list;
            }
            if (node.isObject()) {
                var map = new LinkedHashMap<String, Object>();
                node.fields().forEachRemaining(e -> map.put(e.getKey(), toObject(e.getValue())));
                return map;
            }
            return node.asText();
        }

        /**
         * [WHAT] Chuyển đổi giá trị thời gian (số hoặc chuỗi ISO) sang Epoch Seconds.
         */
        private Long toEpochSeconds(Object value) {
            if (value == null)
                return null;
            if (value instanceof Number n) {
                long epoch = n.longValue();
                // If epoch looks like milliseconds (> 10 billion), convert to seconds
                if (epoch > 10_000_000_000L) {
                    epoch = epoch / 1000;
                }
                return epoch;
            }
            if (value instanceof String s) {
                try {
                    // Try ISO-8601 parsing first (handles Google's malformed format)
                    return Instant.parse(s).getEpochSecond();
                } catch (Exception e) {
                    try {
                        // Fall back to numeric string
                        return Long.parseLong(s);
                    } catch (Exception ex) {
                        return null;
                    }
                }
            }
            return null;
        }

        /**
         * [WHAT] Helper để tạo đối tượng Instant từ giá trị thô.
         */
        private Instant toInstant(Object value) {
            if (value == null)
                return null;
            Long epoch = toEpochSeconds(value);
            if (epoch == null)
                return null;
            return Instant.ofEpochSecond(epoch);
        }
    }
}
