package com.example.project.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * [WHAT] Filter ngăn chặn trình duyệt lưu trữ cache cho các trang HTML.
 * [WHY] Khi người dùng đăng xuất và nhấn nút "Back" trên trình duyệt, filter này đảm bảo trình duyệt 
 * phải thực hiện request mới thay vì hiển thị nội dung cũ từ cache. Điều này giúp hệ thống Security 
 * có thể chặn truy cập và redirect về trang login nếu session đã hết hạn.
 * [ANNOTATIONS]
 * - @Component: Đăng ký filter như một Spring Bean.
 * - @Order(1): Thiết lập thứ tự ưu tiên cao cho filter này trong chuỗi lọc.
 */
@Component
@Order(1)
public class NoStoreSensitivePagesFilter extends OncePerRequestFilter {

    /**
     * [WHAT] Quyết định các yêu cầu nào không cần áp dụng filter này.
     * [WHY] Các tài nguyên tĩnh (CSS, JS, Images) nên được cache để tối ưu hiệu năng tải trang.
     * 
     * @param request HTTP request cần kiểm tra
     * @return true nếu là tài nguyên tĩnh, false nếu là trang nội dung cần bảo mật cache
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String p = pathWithoutContext(request);
        if (p.startsWith("/css/") || p.startsWith("/js/") || p.startsWith("/images/")) {
            return true;
        }
        if ("/favicon.svg".equals(p)) {
            return true;
        }
        return false;
    }

    /**
     * [WHAT] Thực hiện thiết lập các Header ngăn chặn cache trong phản hồi HTTP.
     * [WHY] Sử dụng Cache-Control, Pragma và Expires để đảm bảo tính tương thích với nhiều loại trình duyệt.
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate, private, max-age=0");
        response.setHeader("Pragma", "no-cache");
        response.setHeader("Expires", "0");
        filterChain.doFilter(request, response);
    }

    /**
     * [WHAT] Trích xuất đường dẫn tương đối từ request, loại bỏ context path.
     * [WHY] Đảm bảo logic so sánh đường dẫn trong {@link #shouldNotFilter} hoạt động ổn định 
     * bất kể ứng dụng được deploy ở root hay sub-path.
     * 
     * @param request HTTP request đầu vào
     * @return Chuỗi URI đã loại bỏ context path
     */
    private static String pathWithoutContext(HttpServletRequest request) {
        String context = request.getContextPath();
        String uri = request.getRequestURI();
        if (context != null && !context.isEmpty() && uri.startsWith(context)) {
            String p = uri.substring(context.length());
            return p.isEmpty() ? "/" : p;
        }
        return uri;
    }
}
