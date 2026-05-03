package com.example.project.security;

import com.example.project.entity.Setting;
import com.example.project.entity.User;
import com.example.project.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Set;

/**
 * [WHAT] Service xử lý thông tin người dùng dựa trên giao thức OpenID Connect (OIDC).
 * 
 * [WHY] Mở rộng OidcUserService mặc định để tích hợp với hệ thống quản lý người dùng nội bộ, 
 * cho phép đồng bộ hóa dữ liệu từ Google ID Token và kiểm soát trạng thái tài khoản.
 * 
 * [ANNOTATIONS]
 * - @Service: Đăng ký bean trong Spring Security.
 */
@Service
@RequiredArgsConstructor
public class CustomOidcUserService extends OidcUserService {

    private final UserRepository userRepository;

    /**
     * [WHAT] Tải và xác thực thông tin người dùng OIDC.
     * 
     * [WHY] Chuyển đổi định danh từ Google thành đối tượng người dùng có đầy đủ quyền hạn nội bộ (Authorities).
     * 
     * @param userRequest Yêu cầu người dùng OIDC.
     * @return Đối tượng DefaultOidcUser đã được gán vai trò.
     * @throws OAuth2AuthenticationException Nếu tài khoản bị khóa hoặc không được cấp phép.
     */
    @Override
    public OidcUser loadUser(OidcUserRequest userRequest) throws OAuth2AuthenticationException {
        // [STEP 1] Lấy thông tin thô từ OpenID Provider
        OidcUser oidcUser = super.loadUser(userRequest);

        String email = oidcUser.getEmail();
        if (email == null || email.isBlank()) {
            throw new OAuth2AuthenticationException("Google account email is missing.");
        }
        email = email.trim();

        // [STEP 2] Đối soát và kiểm tra trạng thái tài khoản trong Database
        User appUser = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new OAuth2AuthenticationException("Email is not approved for login."));

        if (!Boolean.TRUE.equals(appUser.getStatus())) {
            throw new OAuth2AuthenticationException("This account is deactivated.");
        }

        // [STEP 3] Đồng bộ hóa thông tin cá nhân
        String fullName = oidcUser.getFullName();
        String username = email.contains("@") ? email.substring(0, email.indexOf('@')) : email;
        if (fullName != null && !fullName.isBlank() && (appUser.getFullName() == null || !fullName.equals(appUser.getFullName()))) {
            appUser.setFullName(fullName);
        }
        if (appUser.getUsername() == null || appUser.getUsername().isBlank()) {
            appUser.setUsername(username);
        }
        userRepository.save(appUser);

        // [STEP 4] Ánh xạ vai trò và gán quyền hạn
        Set<GrantedAuthority> authorities = new HashSet<>();
        Setting role = appUser.getRole();
        if (role == null || role.getValue() == null || role.getValue().isBlank()) {
            throw new OAuth2AuthenticationException("Account role is not configured.");
        }
        authorities.add(new SimpleGrantedAuthority(RoleMapper.toAuthority(role.getValue())));
        authorities.add(new SimpleGrantedAuthority("AUTHENTICATED"));

        return new DefaultOidcUser(authorities, oidcUser.getIdToken(), oidcUser.getUserInfo(), "email");
    }
}
