package com.example.project.security;

import com.example.project.entity.User;
import com.example.project.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Set;

/**
 * [WHAT] Service quản lý việc tải thông tin người dùng cho phương thức đăng nhập bằng tài khoản cục bộ (Username/Password).
 * 
 * [WHY] Spring Security sử dụng service này để xác thực người dùng dựa trên dữ liệu lưu trữ nội bộ, 
 * đồng thời kiểm soát các điều kiện truy cập như trạng thái kích hoạt tài khoản và gán quyền hạn tương ứng.
 * 
 * [ANNOTATIONS]
 * - @Service: Đăng ký bean xử lý UserDetails.
 * - @RequiredArgsConstructor: Inject UserRepository tự động.
 */
@Service
@RequiredArgsConstructor
public class LocalAccountUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    /**
     * [WHAT] Tìm kiếm và nạp thông tin người dùng dựa trên tên đăng nhập.
     * 
     * [WHY] Phương thức này thực hiện các bước kiểm tra tiên quyết: sự tồn tại của người dùng, 
     * trạng thái tài khoản và tính hợp lệ của vai trò được gán.
     * 
     * @param username Tên đăng nhập người dùng nhập từ form.
     * @return Đối tượng UserDetails chứa thông tin bảo mật của người dùng.
     * @throws UsernameNotFoundException Nếu không tìm thấy người dùng hoặc tài khoản bị vô hiệu hóa.
     */
    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        // [STEP 1] Tìm kiếm người dùng trong cơ sở dữ liệu
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Username does not exist."));

        // [STEP 2] Kiểm tra trạng thái hoạt động của tài khoản
        if (!Boolean.TRUE.equals(user.getStatus())) {
            throw new UsernameNotFoundException("Account is inactive.");
        }

        // [STEP 3] Xác thực vai trò và ánh xạ sang Authority của Spring Security
        if (user.getRole() == null || user.getRole().getValue() == null) {
            throw new UsernameNotFoundException("Role is missing.");
        }
        String authority = RoleMapper.toAuthority(user.getRole().getValue());

        String password = user.getPassword();
        if (password == null || password.isBlank()) {
            throw new UsernameNotFoundException("Password is not configured.");
        }

        Set<SimpleGrantedAuthority> authorities = new HashSet<>();
        authorities.add(new SimpleGrantedAuthority(authority));

        // Trả về đối tượng User chuẩn của Spring Security
        return new org.springframework.security.core.userdetails.User(
                user.getUsername(),
                password,
                authorities
        );
    }
}

