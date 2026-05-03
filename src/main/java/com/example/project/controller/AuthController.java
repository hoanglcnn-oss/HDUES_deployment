package com.example.project.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * [WHAT] Controller quản lý các yêu cầu liên quan đến xác thực người dùng (Authentication).
 * 
 * [WHY] Tập trung xử lý luồng đăng nhập và hiển thị giao diện đăng nhập cho người dùng.
 * 
 * [ANNOTATIONS]
 * - @Controller: Đánh dấu class xử lý các yêu cầu web và trả về View.
 */
@Controller
public class AuthController {

    /**
     * [WHAT] Hiển thị trang đăng nhập.
     * 
     * [WHY] Cung cấp giao diện để người dùng nhập thông tin tài khoản, đồng thời tiếp nhận tham số lỗi 
     * từ Spring Security để thông báo cho người dùng khi đăng nhập thất bại.
     * 
     * @param error (Tùy chọn) Chuỗi thông báo lỗi nếu quá trình đăng nhập trước đó không thành công.
     * @return Tên template "login" để Spring MVC tìm và render.
     */
    @GetMapping("/login")
    public String login(@RequestParam(name = "error", required = false) String error) {
        return "login";
    }
}
