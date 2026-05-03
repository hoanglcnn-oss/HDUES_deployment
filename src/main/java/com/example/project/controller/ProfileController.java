package com.example.project.controller;

import com.example.project.entity.User;
import com.example.project.service.ProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * [WHAT] Controller quản lý thông tin cá nhân (Profile) của người dùng.
 * 
 * [WHY] Cho phép người dùng xem thông tin tài khoản, cập nhật các trường có thể chỉnh sửa 
 * (như họ tên, email) và đổi mật khẩu đối với tài khoản cục bộ.
 * 
 * [ANNOTATIONS]
 * - @Controller: Xử lý request web.
 * - @RequiredArgsConstructor: Tự động inject ProfileService thông qua constructor của Lombok.
 */
@Controller
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService profileService;

    /**
     * [WHAT] Hiển thị trang hồ sơ cá nhân.
     * 
     * [WHY] Cần phân loại xem user là tài khoản OAuth2 (Google) hay tài khoản Local để ẩn/hiện 
     * các chức năng chỉnh sửa tương ứng, bảo vệ tính toàn vẹn dữ liệu từ các nhà cung cấp bên thứ ba.
     * 
     * @param model Model để truyền dữ liệu user và các cờ trạng thái xuống View.
     * @param authentication Thông tin xác thực của người dùng hiện tại.
     * @param edit Tham số truy vấn để kích hoạt chế độ chỉnh sửa trên giao diện (mặc định là null/false).
     * @return Tên template "profile" để hiển thị hồ sơ.
     */
    @GetMapping("/profile")
    public String profile(Model model, Authentication authentication,
                          @RequestParam(required = false) Boolean edit) {
        // [STEP 1] Lấy thông tin user hiện tại từ service xác thực
        User profileUser = profileService.getCurrentAppUser(authentication);
        
        // [STEP 2] Thiết lập các cờ trạng thái cho View
        model.addAttribute("profileUser", profileUser);
        model.addAttribute("isProfileEditable", profileService.canEditProfile(authentication));
        model.addAttribute("isLocalAccount", !profileService.isOAuthSession(authentication)
                && profileService.canEditProfile(authentication));
        model.addAttribute("profileEditMode", Boolean.TRUE.equals(edit));
        model.addAttribute("activeMenu", "profile");
        
        return "profile";
    }

    /**
     * [WHAT] Cập nhật thông tin cơ bản của hồ sơ.
     * 
     * @param authentication Thông tin xác thực người dùng.
     * @param fullName Họ và tên mới.
     * @param email Email mới.
     * @param redirectAttributes Dùng để truyền thông báo kết quả.
     * @return Redirect về trang profile (thành công) hoặc trang edit (thất bại).
     */
    @PostMapping("/profile")
    public String updateProfile(Authentication authentication,
                                @RequestParam("fullName") String fullName,
                                @RequestParam("email") String email,
                                RedirectAttributes redirectAttributes) {
        try {
            profileService.updateEditableProfile(authentication, fullName, email);
            redirectAttributes.addFlashAttribute("successMessage", "Profile updated successfully.");
            return "redirect:/profile";
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/profile?edit=true";
        }
    }

    /**
     * [WHAT] Xử lý yêu cầu thay đổi mật khẩu.
     * 
     * @param authentication Thông tin xác thực người dùng.
     * @param currentPassword Mật khẩu hiện tại để xác minh.
     * @param newPassword Mật khẩu mới mong muốn.
     * @param confirmPassword Nhập lại mật khẩu mới để khớp.
     * @param redirectAttributes Dùng để truyền thông báo kết quả.
     * @return Redirect về trang profile hoặc quay lại trang edit nếu có lỗi.
     */
    @PostMapping("/profile/password")
    public String changePassword(Authentication authentication,
                                 @RequestParam("currentPassword") String currentPassword,
                                 @RequestParam("newPassword") String newPassword,
                                 @RequestParam("confirmPassword") String confirmPassword,
                                 RedirectAttributes redirectAttributes) {
        try {
            profileService.changePassword(authentication, currentPassword, newPassword, confirmPassword);
            redirectAttributes.addFlashAttribute("successMessage", "Password changed successfully.");
            return "redirect:/profile";
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/profile?edit=true";
        }
    }
}
