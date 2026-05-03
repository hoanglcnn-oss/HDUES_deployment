package com.example.project.service;

import com.example.project.entity.User;
import com.example.project.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.Set;

/**
 * [WHAT] Service quản lý thông tin hồ sơ cá nhân và thay đổi mật khẩu của người dùng.
 * 
 * [WHY] Cung cấp các nghiệp vụ bảo mật để trích xuất thông tin người dùng từ phiên đăng nhập, 
 * kiểm tra quyền hạn chỉnh sửa và quản lý mật khẩu an toàn.
 * 
 * [ANNOTATIONS]
 * - @Service: Đăng ký bean nghiệp vụ.
 * - @RequiredArgsConstructor: Tự động tạo constructor inject UserRepository và PasswordEncoder.
 */
@Service
@RequiredArgsConstructor
public class ProfileService {

    /**
     * Danh sách các quyền hạn (Authorities) được phép chỉnh sửa thông tin hồ sơ thủ công.
     */
    private static final Set<String> EDIT_PROFILE_AUTHORITIES = Set.of("ROLE_ADMIN", "ROLE_TRAINING_DEPARTMENT");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    /**
     * [WHAT] Trích xuất thực thể User tương ứng với thông tin xác thực hiện tại.
     * 
     * [WHY] Chuyển đổi đối tượng Principal trừu tượng của Spring Security thành thực thể Database 
     * để xử lý nghiệp vụ, hỗ trợ cả đăng nhập Local và Google OAuth2.
     * 
     * @param authentication Đối tượng xác thực từ SecurityContext.
     * @return Thực thể User nạp từ Database.
     * @throws IllegalStateException Nếu không xác thực được hoặc không tìm thấy bản ghi người dùng.
     */
    public User getCurrentAppUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new IllegalStateException("Not authenticated.");
        }
        Object principal = authentication.getPrincipal();

        // [STEP 1] Xử lý cho người dùng đăng nhập qua Google (OAuth2)
        if (principal instanceof OAuth2User oauth2User) {
            String email = oauth2User.getAttribute("email");
            if (email == null || email.isBlank()) {
                throw new IllegalStateException("Email is missing from session.");
            }
            return userRepository.findByEmailIgnoreCase(email.trim())
                    .orElseThrow(() -> new IllegalStateException("User record not found."));
        }

        // [STEP 2] Xử lý cho người dùng đăng nhập cục bộ (Username/Password)
        if (principal instanceof UserDetails userDetails) {
            return userRepository.findByUsername(userDetails.getUsername())
                    .orElseThrow(() -> new IllegalStateException("User record not found."));
        }

        // [STEP 3] Fallback xử lý cho principal dạng tên định danh thuần túy
        String username = authentication.getName();
        if (username != null && !username.isBlank()) {
            return userRepository.findByUsername(username.trim())
                    .orElseThrow(() -> new IllegalStateException("User record not found."));
        }
        throw new IllegalStateException("Unsupported login type.");
    }

    /**
     * [WHAT] Kiểm tra phiên đăng nhập hiện tại có phải qua OAuth2 hay không.
     * [WHY] Một số tính năng như đổi mật khẩu sẽ bị khóa đối với tài khoản OAuth2.
     * 
     * @param authentication Đối tượng xác thực.
     * @return true nếu là phiên OAuth2, ngược lại false.
     */
    public boolean isOAuthSession(Authentication authentication) {
        return authentication != null && authentication.getPrincipal() instanceof OAuth2User;
    }

    /**
     * [WHAT] Kiểm tra người dùng có quyền chỉnh sửa thông tin hồ sơ hay không.
     * [WHY] Quy định nghiệp vụ: Chỉ Admin và Phòng đào tạo mới được phép sửa đổi hồ sơ thủ công.
     * 
     * @param authentication Đối tượng xác thực.
     * @return true nếu có quyền, ngược lại false.
     */
    public boolean canEditProfile(Authentication authentication) {
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(a -> EDIT_PROFILE_AUTHORITIES.contains(a.getAuthority()));
    }

    /**
     * [WHAT] Cập nhật thông tin cơ bản của hồ sơ người dùng.
     * 
     * @param authentication Phiên đăng nhập hiện tại.
     * @param fullName Họ tên mới.
     * @param email Email mới.
     * @throws IllegalArgumentException Nếu thiếu thông tin, email trùng lặp hoặc không đủ quyền.
     */
    @Transactional
    public void updateEditableProfile(Authentication authentication, String fullName, String email) {
        if (!canEditProfile(authentication)) {
            throw new IllegalArgumentException("You are not allowed to edit this profile.");
        }
        User user = getCurrentAppUser(authentication);
        if (fullName == null || fullName.isBlank()) {
            throw new IllegalArgumentException("Full name is required.");
        }
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Email is required.");
        }
        String trimmedEmail = email.trim();
        userRepository.findByEmailIgnoreCase(trimmedEmail)
                .filter(other -> !Objects.equals(other.getId(), user.getId()))
                .ifPresent(other -> {
                    throw new IllegalArgumentException("Email is already used by another account.");
                });
        user.setFullName(fullName.trim());
        user.setEmail(trimmedEmail);
        userRepository.save(user);
    }

    /**
     * [WHAT] Thay đổi mật khẩu cho tài khoản đăng nhập cục bộ.
     * 
     * @param authentication Phiên đăng nhập hiện tại.
     * @param currentPassword Mật khẩu cũ.
     * @param newPassword Mật khẩu mới.
     * @param confirmPassword Xác nhận mật khẩu mới.
     * @throws IllegalArgumentException Nếu sai mật khẩu cũ, không khớp mật khẩu mới hoặc không đủ quyền.
     */
    @Transactional
    public void changePassword(Authentication authentication, String currentPassword,
                               String newPassword, String confirmPassword) {
        if (!canEditProfile(authentication)) {
            throw new IllegalArgumentException("You are not allowed to change password.");
        }
        if (isOAuthSession(authentication)) {
            throw new IllegalArgumentException("Password change is only for accounts that sign in with username and password.");
        }
        if (currentPassword == null || currentPassword.isBlank()
                || newPassword == null || newPassword.isBlank()
                || confirmPassword == null || confirmPassword.isBlank()) {
            throw new IllegalArgumentException("Please fill in all password fields.");
        }
        if (!newPassword.equals(confirmPassword)) {
            throw new IllegalArgumentException("New password and confirmation do not match.");
        }
        if (newPassword.length() < 6) {
            throw new IllegalArgumentException("New password must be at least 6 characters.");
        }
        User user = getCurrentAppUser(authentication);
        String stored = user.getPassword();
        if (stored == null || stored.isBlank()) {
            throw new IllegalArgumentException("No password is set for this account.");
        }
        if (!passwordEncoder.matches(currentPassword, stored)) {
            throw new IllegalArgumentException("Current password is incorrect.");
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }
}
