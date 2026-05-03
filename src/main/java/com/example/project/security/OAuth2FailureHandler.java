package com.example.project.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * [WHAT] Bộ xử lý sự kiện khi quá trình đăng nhập qua OAuth2 (Google) thất bại.
 * 
 * [WHY] Cung cấp cơ chế ghi log lỗi chi tiết phục vụ việc truy vết (traceability) và 
 * chuyển hướng người dùng về trang đăng nhập với thông điệp lỗi cụ thể, giúp cải thiện trải nghiệm người dùng.
 * 
 * [ANNOTATIONS]
 * - @Component: Đăng ký bean trong Spring Context.
 * - @Slf4j: Hỗ trợ ghi log lỗi xác thực.
 */
@Component
@Slf4j
public class OAuth2FailureHandler implements AuthenticationFailureHandler {

    /**
     * [WHAT] Xử lý ngoại lệ xảy ra trong luồng xác thực OAuth2.
     * 
     * [WHY] Trích xuất thông tin lỗi từ Provider (Google) hoặc từ logic kiểm tra nội bộ 
     * (như tài khoản bị khóa) để truyền đạt rõ ràng nguyên nhân thất bại cho người dùng.
     * 
     * @param request HTTP request hiện tại.
     * @param response HTTP response dùng để redirect.
     * @param exception Ngoại lệ xác thực được ném ra từ CustomOAuth2UserService.
     */
    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException, ServletException {
        String errorMsg = exception.getMessage();
        String redirectUrl = "/login?error=";

        // [STEP 1] Phân loại và trích xuất thông điệp lỗi
        if (exception instanceof OAuth2AuthenticationException oauth2Ex) {
            if (oauth2Ex.getError() != null && oauth2Ex.getError().getDescription() != null) {
                errorMsg = oauth2Ex.getError().getDescription();
            } else {
                errorMsg = oauth2Ex.getError() != null
                        ? oauth2Ex.getError().getErrorCode()
                        : oauth2Ex.getMessage();
            }
            log.error("[OAuth2 Failure] Error: '{}' | Description: '{}'",
                    oauth2Ex.getError() != null ? oauth2Ex.getError().getErrorCode() : "N/A", errorMsg);
        } else {
            log.error("[OAuth2 Failure] Non-OAuth2 exception: {}", errorMsg, exception);
        }

        log.error("[OAuth2 Failure] Full trace: ", exception);

        // [STEP 2] Mã hóa thông điệp và thực hiện điều hướng quay lại trang đăng nhập
        response.sendRedirect(redirectUrl + java.net.URLEncoder.encode(errorMsg, java.nio.charset.StandardCharsets.UTF_8));
    }
}
