package com.example.project.controller;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * [WHAT] Controller điều hướng trung tâm (Landing Controller) cho ứng dụng.
 * 
 * [WHY] Xử lý logic phân luồng người dùng ngay sau khi đăng nhập thành công hoặc khi truy cập vào root URL ("/"). 
 * Đảm bảo người dùng được đưa đến đúng phân hệ dựa trên vai trò của họ trong hệ thống.
 * 
 * [ANNOTATIONS]
 * - @Controller: Đánh dấu class xử lý các yêu cầu web và trả về các View tĩnh hoặc lệnh redirect.
 */
@Controller
public class HomeController {

    /**
     * [WHAT] Điều hướng người dùng dựa trên quyền hạn (Authorities).
     * 
     * [WHY] Tự động hóa việc chọn trang đích (Dashboard đào tạo, Quản lý lớp của giáo viên, 
     * hoặc Danh sách lớp của học sinh), giảm thiểu các thao tác thủ công từ phía người dùng.
     * 
     * @param authentication Đối tượng chứa thông tin xác thực và danh sách quyền của người dùng hiện tại (được Spring Security tự động inject).
     * @return Chuỗi lệnh redirect tới đường dẫn phân hệ tương ứng (ví dụ: "redirect:/training/dashboard").
     */
    @GetMapping("/")
    public String home(Authentication authentication) {
        // [STEP 1] Kiểm tra trạng thái xác thực. Nếu chưa đăng nhập, đưa về trang login.
        if (authentication == null) {
            return "redirect:/login";
        }

        // [STEP 2] Kiểm tra vai trò Admin hoặc Bộ phận đào tạo -> Chuyển đến Dashboard chung.
        boolean isAdmin = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_ADMIN"::equals);
        if (isAdmin) {
            return "redirect:/training/dashboard";
        }

        boolean isTrainingDepartment = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_TRAINING_DEPARTMENT"::equals);
        if (isTrainingDepartment) {
            return "redirect:/training/dashboard";
        }

        // [STEP 3] Kiểm tra vai trò Giáo viên -> Chuyển đến danh sách lớp đang dạy.
        boolean isTeacher = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_TEACHER"::equals);
        if (isTeacher) {
            return "redirect:/teacher/classes";
        }

        // [STEP 4] Kiểm tra vai trò Học sinh -> Chuyển đến danh sách lớp đang học.
        boolean isStudent = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_STUDENT"::equals);
        if (isStudent) {
            return "redirect:/student/classes";
        }

        // [STEP 5] Trường hợp có quyền nhưng không khớp với các luồng trên -> Báo lỗi không được phép.
        return "redirect:/login?error=unauthorized";
    }
}
