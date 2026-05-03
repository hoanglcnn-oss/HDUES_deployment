package com.example.project.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * [WHAT] Bộ xử lý sự kiện ngay sau khi người dùng đăng nhập thành công.
 * 
 * [WHY] Đảm bảo người dùng được điều hướng đến đúng trang chức năng tương ứng với vai trò của họ (Landing Page), 
 * thay vì quay lại các trang cũ không còn phù hợp hoặc trang chủ mặc định.
 * 
 * [ANNOTATIONS]
 * - @Component: Đăng ký bean để inject vào SecurityConfig.
 */
@Component
public class LoginSuccessHandler extends SavedRequestAwareAuthenticationSuccessHandler {

    public LoginSuccessHandler() {
        // Luôn sử dụng URL đích do hệ thống chỉ định thay vì các yêu cầu đã lưu trước đó (SavedRequest)
        setAlwaysUseDefaultTargetUrl(true);
    }

    /**
     * [WHAT] Phân loại vai trò người dùng và thiết lập URL điều hướng tương ứng.
     * 
     * [WHY] Khắc phục lỗi "Round 1 Failed": Trước đây hệ thống thiếu logic phân quyền điều hướng khiến người dùng 
     * rơi vào các trang không mong muốn. Logic hiện tại đảm bảo Admin/Đào tạo vào Dashboard, GV/SV vào danh sách lớp.
     * 
     * @param request HTTP request hiện tại.
     * @param response HTTP response dùng để điều hướng.
     * @param authentication Đối tượng chứa thông tin quyền hạn của người dùng.
     */
    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws ServletException, IOException {
        
        Set<String> authorities = authentication.getAuthorities()
                .stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());

        // Phân luồng điều hướng dựa trên Authority
        if (authorities.contains("ROLE_ADMIN") || authorities.contains("ROLE_TRAINING_DEPARTMENT")) {
            setDefaultTargetUrl("/training/dashboard");
        } else if (authorities.contains("ROLE_TEACHER")) {
            setDefaultTargetUrl("/teacher/classes");
        } else if (authorities.contains("ROLE_STUDENT")) {
            setDefaultTargetUrl("/student/classes");
        } else {
            setDefaultTargetUrl("/login?error=unauthorized");
        }

        super.onAuthenticationSuccess(request, response, authentication);
    }
}

