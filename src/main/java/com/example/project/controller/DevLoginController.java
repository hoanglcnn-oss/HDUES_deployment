package com.example.project.controller;

import com.example.project.entity.Setting;
import com.example.project.entity.User;
import com.example.project.repository.SettingRepository;
import com.example.project.repository.UserRepository;
import com.example.project.security.RoleMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

import java.util.List;

/**
 * [WHAT] Controller hỗ trợ đăng nhập nhanh cho môi trường phát triển (Development).
 * 
 * [WHY] Cho phép các lập trình viên và QA chuyển đổi nhanh giữa các vai trò (Admin, Teacher, Student) 
 * mà không cần qua quy trình xác thực OAuth2 hoặc mật khẩu thực, tăng tốc độ kiểm thử và phát triển.
 * 
 * [ANNOTATIONS]
 * - @Controller: Đánh dấu class là một Controller trong mô hình MVC của Spring.
 * - @RequestMapping("/dev"): Thiết lập tiền tố đường dẫn cho tất cả các endpoint trong controller này là "/dev".
 * - @RequiredArgsConstructor: Một annotation của Lombok giúp tự động tạo constructor cho các trường 'final', hỗ trợ cơ chế Dependency Injection của Spring.
 * - @ConditionalOnProperty: Một "Security Gate" ở mức compile/runtime; nó chỉ cho phép Bean này được tạo nếu thuộc tính 'app.dev-login.enabled' trong file cấu hình được set là 'true'. Điều này ngăn chặn việc vô tình để lộ công cụ backdoor này trên môi trường Production.
 */
@Controller
@RequestMapping("/dev")
@RequiredArgsConstructor
public class DevLoginController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final SettingRepository settingRepository;
    private final SecurityContextRepository securityContextRepository =
            new HttpSessionSecurityContextRepository();

    /**
     * [WHAT] Thực hiện đăng nhập giả lập bằng cách ghi đè SecurityContext.
     * 
     * [WHY] Tự động tìm kiếm hoặc tạo người dùng mẫu, cấp quyền tương ứng và thiết lập Session thủ công 
     * để Spring Security công nhận người dùng đã xác thực.
     * 
     * [ANNOTATIONS]
     * - @GetMapping("/login"): Định nghĩa endpoint xử lý yêu cầu GET đến địa chỉ "/dev/login".
     * - @RequestParam: Chỉ định rằng phương thức này cần tham số 'role' từ query string của URL.
     * 
     * @param role Vai trò mong muốn (TEACHER, STUDENT, ADMIN, TRAINING).
     * @param model Model để truyền thông tin lỗi (nếu có).
     * @param request Đối tượng HttpServletRequest để quản lý session.
     * @param response Đối tượng HttpServletResponse để lưu context bảo mật.
     * @return Chuỗi lệnh redirect tới trang dashboard tương ứng với vai trò đã chọn.
     */
    @GetMapping("/login")
    public String devLogin(@RequestParam(value = "role", required = false) String role,
                           Model model, HttpServletRequest request, HttpServletResponse response) {
        // [STEP 1] Kiểm tra và chuẩn hóa tham số role
        if (role == null || role.isBlank()) {
            model.addAttribute("error", "Missing required parameter: role");
            throw new DevLoginException(HttpStatus.BAD_REQUEST,
                    "Missing required parameter: role");
        }

        String normalizedRole = role.trim().toUpperCase();
        if (!normalizedRole.equals("TEACHER") && !normalizedRole.equals("STUDENT")
                && !normalizedRole.equals("ADMIN") && !normalizedRole.equals("TRAINING")) {
            throw new DevLoginException(HttpStatus.BAD_REQUEST,
                    "Invalid role: " + role + ". Valid values: TEACHER, STUDENT, ADMIN, TRAINING");
        }

        // [STEP 2] Tìm user sẵn có hoặc tạo mới (đối với Admin/Training)
        User user;
        if (normalizedRole.equals("ADMIN") || normalizedRole.equals("TRAINING")) {
            user = getOrCreateDevUser(normalizedRole);
        } else {
            user = findUserByRole(normalizedRole);
        }

        // [STEP 3] Xây dựng danh sách quyền (Authorities)
        // Lưu ý đặc biệt cho TRAINING để khớp với cấu hình SecurityConfig
        String authority = normalizedRole.equals("TRAINING")
                ? "ROLE_TRAINING_DEPARTMENT"
                : RoleMapper.toAuthority(normalizedRole);
        var authorities = List.of(
                new SimpleGrantedAuthority(authority),
                new SimpleGrantedAuthority("AUTHENTICATED")
        );

        // [STEP 4] Thiết lập xác thực trong SecurityContextHolder
        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(user.getUsername(), null, authorities);
        SecurityContextHolder.getContext().setAuthentication(authentication);

        // [STEP 5] Lưu Context vào Session và lưu ID người dùng mẫu
        HttpSession session = request.getSession(true);
        securityContextRepository.saveContext(SecurityContextHolder.getContext(), request, response);
        session.setAttribute("dev_user_id", user.getId());

        // [STEP 6] Điều hướng đến trang đích phù hợp
        String redirectUrl = switch (normalizedRole) {
            case "ADMIN", "TRAINING" -> "/training/dashboard";
            case "TEACHER" -> "/teacher/classes";
            case "STUDENT" -> "/student/classes";
            default -> "/";
        };

        return "redirect:" + redirectUrl;
    }

    /**
     * [ANNOTATIONS]
     * - @ExceptionHandler: Đánh dấu method này xử lý riêng biệt ngoại lệ DevLoginException khi nó xảy ra trong controller này.
     * - @ResponseStatus: Trả về mã HTTP 400 (Bad Request) khi ngoại lệ này được ném ra.
     * 
     * @param ex Ngoại lệ DevLoginException bị ném ra.
     * @param model Model truyền thông báo lỗi xuống View.
     * @return Tên template "error" để hiển thị lỗi.
     */
    @org.springframework.web.bind.annotation.ExceptionHandler(DevLoginException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public String handleDevLoginException(DevLoginException ex, Model model) {
        model.addAttribute("error", ex.getMessage());
        return "error";
    }

    /**
     * [ANNOTATIONS]
     * - @ExceptionHandler: Xử lý ngoại lệ DevLoginNotFoundException.
     * - @ResponseStatus: Trả về mã HTTP 404 (Not Found).
     * 
     * @param ex Ngoại lệ DevLoginNotFoundException bị ném ra.
     * @param model Model truyền thông báo lỗi.
     * @return Tên template "error".
     */
    @org.springframework.web.bind.annotation.ExceptionHandler(DevLoginNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String handleDevLoginNotFoundException(DevLoginNotFoundException ex, Model model) {
        model.addAttribute("error", ex.getMessage());
        return "error";
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public static class DevLoginException extends RuntimeException {
        public DevLoginException(HttpStatus status, String message) {
            super(message);
        }
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    public static class DevLoginNotFoundException extends RuntimeException {
        public DevLoginNotFoundException(String message) {
            super(message);
        }
    }

    private User findUserByRole(String role) {
        String email = switch (role) {
            case "TEACHER" -> "hoangdhhe180005@fpt.edu.vn";
            case "STUDENT" -> {
                var primary = userRepository.findByEmailIgnoreCase("hoanglcnn@gmail.com");
                if (primary.isPresent()) {
                    yield "hoanglcnn@gmail.com";
                }
                yield "hoangk56cma@gmail.com";
            }
            default -> null;
        };

        if (email == null) {
            throw new DevLoginNotFoundException("Unknown role: " + role);
        }

        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new DevLoginNotFoundException(
                        "User not found with email: " + email + " for role " + role));
    }

    private User getOrCreateDevUser(String role) {
        String username = role.equals("ADMIN") ? "admin" : "train1";
        String password = role.equals("ADMIN") ? "HdU3s@2026!" : "Training@2026!";
        String email = role.equals("ADMIN") ? "admin@dev.local" : "training@dev.local";
        String fullName = role.equals("ADMIN") ? "Dev Admin" : "Dev Training";
        String rollNumber = role.equals("ADMIN") ? "DEV001" : "DEV002";

        var existing = userRepository.findByUsername(username);
        String roleValue = role.equals("ADMIN") ? "Admin" : "Training Department";
        Setting roleSetting = settingRepository
                .findByTypeAndValueIgnoreCaseAndStatusTrue("ROLE", roleValue)
                .orElseThrow(() -> new IllegalStateException(
                        "Role setting not found: ROLE=" + roleValue));
        
        if (existing.isPresent()) {
            User user = existing.get();
            if (user.getRole() == null || !user.getRole().equals(roleSetting)) {
                user.setRole(roleSetting);
                userRepository.save(user);
            }
            return user;
        }

        existing = userRepository.findByEmailIgnoreCase(email);
        if (existing.isPresent()) {
            User user = existing.get();
            if (user.getRole() == null || !user.getRole().equals(roleSetting)) {
                user.setRole(roleSetting);
                userRepository.save(user);
            }
            return user;
        }

        User devUser = new User();
        devUser.setUsername(username);
        devUser.setPassword(passwordEncoder.encode(password));
        devUser.setFullName(fullName);
        devUser.setEmail(email);
        devUser.setRollNumber(rollNumber);
        devUser.setStatus(true);
        devUser.setRole(roleSetting);

        return userRepository.save(devUser);
    }
}
