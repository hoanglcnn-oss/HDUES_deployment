package com.example.project.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * [WHAT] Cấu hình các thiết lập Web MVC cho ứng dụng.
 * [WHY] Điều chỉnh hành vi mặc định của Spring MVC, chẳng hạn như cấu hình lưu trữ tài liệu tải lên (uploads).
 * [ANNOTATIONS]
 * - @Configuration: Đánh dấu class cung cấp các Bean cấu hình cho Spring Context.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Value("${app.upload.dir:uploads}")
    private String uploadDir;

    /**
     * [WHAT] Cấu hình bộ xử lý tài nguyên tĩnh cho thư mục uploads.
     * [WHY] Cho phép người dùng truy cập các tệp tin đã tải lên (hình ảnh, tài liệu) trực tiếp qua URL 
     * (ví dụ: /uploads/abc.png) mà không cần qua Controller xử lý thủ công.
     * 
     * @param registry Đối tượng đăng ký ResourceHandler
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations("file:" + uploadDir + "/");
    }
}