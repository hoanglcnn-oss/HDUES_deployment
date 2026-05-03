package com.example.project.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * [WHAT] Cấu hình các thuộc tính chung cho tất cả các View (Thymeleaf templates).
 * [WHY] Việc cung cấp các flag như isAdmin, isTeacher trực tiếp vào Model giúp giao diện Thymeleaf
 * có thể dễ dàng ẩn/hiện các thành phần điều hướng hoặc nội dung dựa trên vai trò mà không cần
 * lặp lại logic kiểm tra quyền ở từng Controller.
 * [ANNOTATIONS]
 * - @ControllerAdvice: Đánh dấu class này là một global interceptor cho các Controller,
 * cho phép chia sẻ dữ liệu hoặc xử lý exception trên toàn hệ thống.
 */
@ControllerAdvice
public class GlobalViewAttributes {

    /**
     * [WHAT] Kiểm tra người dùng hiện tại có vai trò Admin hay không.
     * [WHY] Trả về boolean để View hiển thị menu quản trị.
     * [ANNOTATIONS]
     * - @ModelAttribute("isAdmin"): Đưa giá trị trả về vào Model với key là "isAdmin".
     *
     * @param authentication Thông tin xác thực của người dùng hiện tại
     * @return true nếu người dùng có quyền ROLE_ADMIN, ngược lại false
     */
    @ModelAttribute("isAdmin")
    public boolean isAdmin(Authentication authentication) {
        return hasAuthority(authentication, "ROLE_ADMIN");
    }

    /**
     * [WHAT] Kiểm tra người dùng hiện tại có thuộc Phòng Đào tạo (Training Department) hay không.
     * [WHY] Trả về boolean để View hiển thị các menu quản lý chương trình học.
     * [ANNOTATIONS]
     * - @ModelAttribute("isTrainingDepartment"): Đưa giá trị trả về vào Model với key là "isTrainingDepartment".
     *
     * @param authentication Thông tin xác thực của người dùng hiện tại
     * @return true nếu người dùng có quyền ROLE_TRAINING_DEPARTMENT, ngược lại false
     */
    @ModelAttribute("isTrainingDepartment")
    public boolean isTrainingDepartment(Authentication authentication) {
        return hasAuthority(authentication, "ROLE_TRAINING_DEPARTMENT");
    }

    /**
     * [WHAT] Kiểm tra người dùng hiện tại có vai trò Giáo viên hay không.
     * [WHY] Trả về boolean để View hiển thị các chức năng chấm điểm, quản lý lớp học.
     * [ANNOTATIONS]
     * - @ModelAttribute("isTeacher"): Đưa giá trị trả về vào Model với key là "isTeacher".
     *
     * @param authentication Thông tin xác thực của người dùng hiện tại
     * @return true nếu người dùng có quyền ROLE_TEACHER, ngược lại false
     */
    @ModelAttribute("isTeacher")
    public boolean isTeacher(Authentication authentication) {
        return hasAuthority(authentication, "ROLE_TEACHER");
    }

    /**
     * [WHAT] Kiểm tra người dùng hiện tại có vai trò Sinh viên hay không.
     * [WHY] Trả về boolean để View hiển thị các chức năng học tập, làm bài tập.
     * [ANNOTATIONS]
     * - @ModelAttribute("isStudent"): Đưa giá trị trả về vào Model với key là "isStudent".
     *
     * @param authentication Thông tin xác thực của người dùng hiện tại
     * @return true nếu người dùng có quyền ROLE_STUDENT, ngược lại false
     */
    @ModelAttribute("isStudent")
    public boolean isStudent(Authentication authentication) {
        return hasAuthority(authentication, "ROLE_STUDENT");
    }

    /**
     * [WHAT] Cung cấp đường dẫn URI hiện tại cho View.
     * [WHY] Giúp Thymeleaf template xác định được menu item nào đang hoạt động (active state) để highlight.
     * [ANNOTATIONS]
     * - @ModelAttribute("currentPath"): Đưa đường dẫn hiện tại vào Model.
     *
     * @param request HTTP request hiện tại
     * @return Chuỗi URI của request (ví dụ: "/admin/accounts")
     */
    @ModelAttribute("currentPath")
    public String currentPath(HttpServletRequest request) {
        return request == null ? "" : request.getRequestURI();
    }

    /**
     * [WHAT] Helper method để kiểm tra quyền hạn cụ thể của người dùng.
     * [WHY] Tái sử dụng logic trích xuất authority từ đối tượng Authentication.
     *
     * @param authentication Đối tượng chứa thông tin xác thực
     * @param authority Tên quyền cần kiểm tra (ví dụ: "ROLE_ADMIN")
     * @return true nếu người dùng có quyền tương ứng, ngược lại false
     */
    private boolean hasAuthority(Authentication authentication, String authority) {
        if (authentication == null) {
            return false;
        }
        Set<String> authorities = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
        return authorities.contains(authority);
    }
}
