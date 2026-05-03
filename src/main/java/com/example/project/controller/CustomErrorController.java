package com.example.project.controller;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.web.error.ErrorAttributeOptions;
import org.springframework.boot.web.servlet.error.ErrorAttributes;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.context.request.ServletWebRequest;

import java.util.Map;

/**
 * [WHAT] Controller tùy chỉnh để xử lý và hiển thị các trang lỗi HTTP.
 * 
 * [WHY] Thay thế các trang lỗi mặc định của máy chủ web bằng giao diện người dùng thống nhất của ứng dụng, 
 * đồng thời cung cấp thông tin lỗi chi tiết và phù hợp với từng loại mã trạng thái (403, 404, 500...).
 * 
 * [ANNOTATIONS]
 * - @Controller: Xử lý các yêu cầu lỗi và điều hướng đến template hiển thị lỗi.
 * - @RequestMapping("/error"): Endpoint mặc định mà Spring Boot gọi tới khi có lỗi xảy ra.
 */
@Controller
public class CustomErrorController implements ErrorController {

    private final ErrorAttributes errorAttributes;

    public CustomErrorController(ErrorAttributes errorAttributes) {
        this.errorAttributes = errorAttributes;
    }

    /**
     * [WHAT] Thu thập thông tin lỗi từ request và chuẩn bị dữ liệu cho View lỗi.
     * 
     * [WHY] Cần trích xuất status code, message và path từ ErrorAttributes để phân loại lỗi 
     * và hiển thị thông điệp dễ hiểu hơn (đặc biệt là ghi đè lỗi Security 401/403).
     * 
     * @param request Đối tượng HttpServletRequest chứa thông tin về lỗi.
     * @param model Model để truyền dữ liệu lỗi xuống template.
     * @return Tên template "error" để hiển thị thông tin lỗi cho người dùng.
     */
    @RequestMapping(value = "/error", produces = MediaType.TEXT_HTML_VALUE)
    public String handleError(HttpServletRequest request, Model model) {
        // [STEP 1] Thu thập các thuộc tính lỗi mặc định từ Spring Boot
        ServletWebRequest webRequest = new ServletWebRequest(request);
        Map<String, Object> errorAttributesMap = errorAttributes.getErrorAttributes(
                webRequest, ErrorAttributeOptions.defaults());

        Integer status = (Integer) errorAttributesMap.getOrDefault("status", 500);
        String message = (String) errorAttributesMap.getOrDefault("message", "");
        String errorPath = (String) errorAttributesMap.getOrDefault("path", "");

        // [STEP 2] Ghi đè thông điệp cho các lỗi bảo mật của Spring Security để thân thiện hơn với người dùng
        if (status == 403) {
            message = "You don't have permission to access this resource.";
        } else if (status == 401) {
            message = "Authentication is required to access this resource.";
        }

        model.addAttribute("status", status.toString());
        model.addAttribute("message", message);
        model.addAttribute("path", errorPath);

        // [STEP 3] Ánh xạ HTTP status sang errorType để template Thymeleaf hiển thị giao diện phù hợp
        String errorType = switch (status) {
            case 403 -> "access-denied";
            case 401, 419 -> "unauthorized";
            case 404 -> "not-found";
            case 500 -> "server-error";
            default -> "general";
        };
        model.addAttribute("errorType", errorType);

        return "error";
    }
}
