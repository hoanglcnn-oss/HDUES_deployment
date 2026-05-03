package com.example.project.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * [WHAT] Controller điều hướng dựa trên URL vai trò tĩnh.
 * 
 * [WHY] Cung cấp các điểm đến cố định cho từng vai trò người dùng. Thường được sử dụng làm URL 
 * "landing page" đơn giản hoặc điểm neo để redirect đến các trang chức năng thực tế của phân hệ đó.
 * 
 * [ANNOTATIONS]
 * - @Controller: Đánh dấu class xử lý các yêu cầu web và trả về các View.
 */
@Controller
public class RoleLandingController {

    /**
     * [WHAT] Điều hướng Admin về Dashboard đào tạo.
     * 
     * @return Lệnh redirect tới "/training/dashboard".
     */
    @GetMapping("/admin")
    public String adminLanding() {
        return "redirect:/training/dashboard";
    }

    /**
     * [WHAT] Điều hướng Bộ phận đào tạo về Dashboard.
     * 
     * @return Lệnh redirect tới "/training/dashboard".
     */
    @GetMapping("/training-department")
    public String trainingDepartmentLanding() {
        return "redirect:/training/dashboard";
    }

    /**
     * [WHAT] Điều hướng Giáo viên về danh sách lớp học của họ.
     * 
     * @return Lệnh redirect tới "/teacher/classes".
     */
    @GetMapping("/teacher")
    public String teacherLanding() {
        return "redirect:/teacher/classes";
    }

    /**
     * [WHAT] Điều hướng Học sinh về danh sách lớp đang tham gia.
     * 
     * @return Lệnh redirect tới "/student/classes".
     */
    @GetMapping("/student")
    public String studentLanding() {
        return "redirect:/student/classes";
    }
}
