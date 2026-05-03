package com.example.project.security;

import com.example.project.entity.Setting;
import com.example.project.entity.User;
import com.example.project.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * [WHAT] Service xử lý thông tin người dùng sau khi xác thực thành công qua Google OAuth2.
 * 
 * [WHY] Đóng vai trò là cầu nối giữa Google Identity và hệ thống nội bộ. Service này chịu trách nhiệm 
 * đối soát email từ Google với cơ sở dữ liệu, đồng bộ hóa thông tin cá nhân và kiểm tra quyền truy cập.
 * 
 * [ANNOTATIONS]
 * - @Service: Đăng ký class như một bean Service trong Spring Context.
 * - @RequiredArgsConstructor: Inject UserRepository tự động.
 * - @Slf4j: Hỗ trợ ghi log phục vụ giám sát quá trình đăng nhập.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CustomOAuth2UserService implements OAuth2UserService<OAuth2UserRequest, OAuth2User> {

    private final UserRepository userRepository;
    private final DefaultOAuth2UserService delegate = new DefaultOAuth2UserService();

    /**
     * [WHAT] Tải và xử lý thông tin chi tiết của người dùng từ Google sau khi xác thực.
     * 
     * [WHY] Spring Security gọi phương thức này để xây dựng đối tượng Authentication. 
     * Tại đây, chúng tôi thực hiện các kiểm tra nghiệp vụ quan trọng như trạng thái tài khoản và gán quyền (Authorities).
     * 
     * @param userRequest Đối tượng chứa thông tin yêu cầu OAuth2.
     * @return Đối tượng OAuth2User chứa các thuộc tính và quyền hạn của người dùng.
     * @throws OAuth2AuthenticationException Nếu email không tồn tại trong hệ thống hoặc tài khoản bị khóa.
     */
    @Override
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        try {
            // [STEP 1] Sử dụng bộ xử lý mặc định để lấy UserInfo thô từ Google
            OAuth2User oauth2User = delegate.loadUser(userRequest);
            Map<String, Object> attributes = oauth2User.getAttributes();
            log.info("[OAuth2] Google user attributes: {}", attributes.keySet());

            String rawEmail = (String) attributes.get("email");
            String name = (String) attributes.get("name");
            
            if (rawEmail == null || rawEmail.isBlank()) {
                log.error("[OAuth2] FAIL: Google account email is missing");
                throw new OAuth2AuthenticationException("Google account email is missing.");
            }
            String email = rawEmail.trim();
            String username = email.contains("@") ? email.substring(0, email.indexOf('@')) : email;

            // [STEP 2] Đối soát email với bảng Users trong Database
            log.info("[OAuth2] Looking up user with email: {}", email);
            User appUser = userRepository.findByEmailIgnoreCase(email)
                    .orElseThrow(() -> {
                        log.error("[OAuth2] FAIL: Email '{}' not found in DB users table", email);
                        return new OAuth2AuthenticationException("Email is not approved for login.");
                    });

            // [STEP 3] Kiểm tra trạng thái hoạt động của tài khoản
            // Round 1 Failed: Thiếu kiểm tra status khi login qua OAuth2, khiến user bị vô hiệu hóa vẫn vào được hệ thống.
            // Fix: Thêm kiểm tra status và chặn đăng nhập nếu tài khoản bị khóa (status != true).
            if (!Boolean.TRUE.equals(appUser.getStatus())) {
                log.error("[OAuth2] FAIL: User '{}' is deactivated (status={})", email, appUser.getStatus());
                throw new OAuth2AuthenticationException("This account is deactivated.");
            }

            // [STEP 4] Đồng bộ hóa thông tin cá nhân (Họ tên, Username)
            if (name != null && !name.isBlank() && (appUser.getFullName() == null || !name.equals(appUser.getFullName()))) {
                log.info("[OAuth2] Updating fullName: '{}' -> '{}'", appUser.getFullName(), name);
                appUser.setFullName(name);
            }
            if (appUser.getUsername() == null || appUser.getUsername().isBlank()) {
                log.info("[OAuth2] Setting username from email: {}", username);
                appUser.setUsername(username);
            }
            userRepository.save(appUser);

            // [STEP 5] Ánh xạ vai trò từ Database sang Spring Security Authorities
            Set<GrantedAuthority> authorities = new HashSet<>();
            Setting role = appUser.getRole();
            if (role == null || role.getValue() == null || role.getValue().isBlank()) {
                log.error("[OAuth2] FAIL: User '{}' has no role configured.", email);
                throw new OAuth2AuthenticationException("Account role is not configured.");
            }

            String authority = RoleMapper.toAuthority(role.getValue());
            authorities.add(new SimpleGrantedAuthority(authority));
            authorities.add(new SimpleGrantedAuthority("AUTHENTICATED"));

            // Xác định thuộc tính tên (name attribute) dùng cho việc hiển thị
            String nameAttr = userRequest.getClientRegistration()
                    .getProviderDetails()
                    .getUserInfoEndpoint()
                    .getUserNameAttributeName();

            if (nameAttr == null || nameAttr.isBlank()) {
                nameAttr = "email";
            }

            log.info("[OAuth2] SUCCESS: User '{}' logged in with authority '{}'", email, authority);
            return new DefaultOAuth2User(authorities, attributes, nameAttr);
            
        } catch (OAuth2AuthenticationException e) {
            log.error("[OAuth2] OAuth2AuthenticationException: {}", e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("[OAuth2] Unexpected error in OAuth2 login flow", e);
            throw new OAuth2AuthenticationException("Login failed: " + e.getMessage());
        }
    }
}

