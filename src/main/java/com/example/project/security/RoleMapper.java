package com.example.project.security;

/**
 * [WHAT] Lớp tiện ích ánh xạ tên vai trò từ Database sang định dạng quyền hạn (Authority) của Spring Security.
 * 
 * [WHY] Đảm bảo tính nhất quán trong việc định danh quyền hạn trên toàn hệ thống bằng cách áp dụng 
 * quy tắc chuẩn hóa duy nhất cho tất cả các nguồn xác thực.
 */
public final class RoleMapper {

    private RoleMapper() {
        // Lớp tiện ích, không cho phép khởi tạo
    }

    /**
     * [WHAT] Chuyển đổi chuỗi tên vai trò thành chuỗi Authority chuẩn Spring Security.
     * 
     * [WHY] Tự động chuẩn hóa: viết hoa toàn bộ, thay thế khoảng trắng/dấu gạch ngang bằng dấu gạch dưới 
     * và thêm tiền tố "ROLE_" bắt buộc.
     * 
     * @param roleValue Giá trị vai trò từ Database (ví dụ: "Teacher", "Admin Account").
     * @return Chuỗi Authority đã chuẩn hóa (ví dụ: "ROLE_TEACHER", "ROLE_ADMIN_ACCOUNT").
     */
    public static String toAuthority(String roleValue) {
        if (roleValue == null || roleValue.isBlank()) {
            return "ROLE_UNKNOWN";
        }
        String normalized = roleValue.trim()
                .replace('-', '_')
                .replace(' ', '_')
                .toUpperCase();
        return "ROLE_" + normalized;
    }
}

