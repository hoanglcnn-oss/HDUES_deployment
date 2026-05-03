package com.example.project.service;

import com.example.project.entity.Setting;
import com.example.project.entity.User;
import com.example.project.repository.SettingRepository;
import com.example.project.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * [WHAT] Service quản lý việc khởi tạo và cấu hình các tài khoản quản trị hệ thống (Local Accounts).
 * 
 * [WHY] Hỗ trợ tạo các tài khoản có quyền cao (Admin, Training Department) sử dụng phương thức đăng nhập bằng mật khẩu truyền thống, 
 * đảm bảo hệ thống luôn có sẵn các vai trò nền tảng ngay cả khi chưa có dữ liệu cấu hình ban đầu.
 * 
 * [ANNOTATIONS]
 * - @Service: Đánh dấu class xử lý nghiệp vụ, được Spring quản lý bean.
 * - @RequiredArgsConstructor: Tự động tạo constructor để inject UserRepository, SettingRepository và PasswordEncoder.
 */
@Service
@RequiredArgsConstructor
public class AdminAccountService {

    private final UserRepository userRepository;
    private final SettingRepository settingRepository;
    private final PasswordEncoder passwordEncoder;

    /**
     * [WHAT] Lấy danh sách các vai trò được phép đăng nhập bằng tài khoản cục bộ (Admin và Training Department).
     * 
     * [WHY] Chỉ giới hạn phương thức đăng nhập Username/Password cho nhân viên quản lý để tăng tính bảo mật, 
     * các vai trò khác như GV/SV sẽ ưu tiên dùng OAuth2.
     * 
     * @return Danh sách các đối tượng Setting đại diện cho vai trò hợp lệ.
     */
    public List<Setting> getAllowedLocalLoginRoles() {
        // [STEP 1] Truy vấn các vai trò đang hoạt động từ bảng cấu hình
        List<Setting> roles = settingRepository.findByTypeAndStatusTrue("ROLE")
                .stream()
                .filter(role -> {
                    String value = role.getValue();
                    return value != null
                            && ("admin".equalsIgnoreCase(value) || "training department".equalsIgnoreCase(value));
                })
                .toList();

        // [STEP 2] Tự động khởi tạo dữ liệu mẫu nếu hệ thống chưa có đủ 2 vai trò quản lý chính
        if (roles.size() < 2) {
            ensureRoleExists("Admin", 1);
            ensureRoleExists("Training Department", 2);
            // [STEP 3] Truy vấn lại sau khi đã bổ sung dữ liệu thiếu
            roles = settingRepository.findByTypeAndStatusTrue("ROLE")
                    .stream()
                    .filter(role -> {
                        String value = role.getValue();
                        return value != null
                                && ("admin".equalsIgnoreCase(value) || "training department".equalsIgnoreCase(value));
                    })
                    .toList();
        }

        return roles;
    }

    /**
     * [WHAT] Tạo mới một tài khoản quản trị hệ thống với thông tin đăng nhập cục bộ.
     * 
     * [WHY] Đảm bảo tính toàn vẹn dữ liệu thông qua việc kiểm tra trùng lặp Username 
     * và chỉ cho phép gán các vai trò quản lý cấp cao.
     * 
     * @param username Tên đăng nhập (không phân biệt hoa thường).
     * @param rawPassword Mật khẩu chưa mã hóa.
     * @param roleId ID của vai trò muốn gán.
     * @throws IllegalArgumentException Nếu role không hợp lệ hoặc username đã tồn tại.
     */
    @Transactional
    public void createLocalAccount(String username, String rawPassword, Long roleId) {
        if (roleId == null) {
            throw new IllegalArgumentException("Role is required.");
        }
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new IllegalArgumentException("Username already exists.");
        }

        Setting role = settingRepository.findById(roleId)
                .orElseThrow(() -> new IllegalArgumentException("Role is invalid."));

        if (role.getValue() == null
                || (!"admin".equalsIgnoreCase(role.getValue()) && !"training department".equalsIgnoreCase(role.getValue()))) {
            throw new IllegalArgumentException("Only Admin and Training Department are allowed.");
        }

        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setRole(role);
        user.setStatus(true);
        userRepository.save(user);
    }

    /**
     * [WHAT] Đảm bảo một vai trò cụ thể luôn tồn tại trong Database.
     * [WHY] Cơ chế "Self-healing" dữ liệu cấu hình, tránh lỗi hệ thống khi bảng Setting bị trống.
     * 
     * @param roleValue Tên vai trò.
     * @param displayOrder Thứ tự hiển thị trên giao diện.
     */
    @Transactional
    protected void ensureRoleExists(String roleValue, int displayOrder) {
        Optional<Setting> existing = settingRepository.findByTypeAndValueIgnoreCaseAndStatusTrue("ROLE", roleValue);
        if (existing.isPresent()) {
            return;
        }

        Setting role = new Setting();
        role.setType("ROLE");
        role.setValue(roleValue);
        role.setDisplayOrder(displayOrder);
        role.setStatus(true);
        settingRepository.save(role);
    }
}

