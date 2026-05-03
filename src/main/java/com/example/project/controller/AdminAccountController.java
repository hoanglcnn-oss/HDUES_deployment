package com.example.project.controller;

import com.example.project.entity.Setting;
import com.example.project.service.AdminAccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * [WHAT] Controller quản lý các thao tác liên quan đến tạo và thiết lập tài khoản Admin.
 * 
 * [WHY] Tách biệt logic quản lý tài khoản Admin để áp dụng các quy tắc bảo mật riêng biệt 
 * và tập trung vào các luồng công việc của quản trị viên hệ thống.
 * 
 * [ANNOTATIONS]
 * - @Controller: Đánh dấu class là một Spring MVC Controller để xử lý các HTTP request và trả về view.
 * - @RequestMapping("/admin/accounts"): Định nghĩa tiền tố URL cho tất cả các endpoint trong class này.
 * - @RequiredArgsConstructor: Tự động tạo constructor cho các field được đánh dấu là final, hỗ trợ Dependency Injection.
 */
@Controller
@RequestMapping("/admin/accounts")
@RequiredArgsConstructor
public class AdminAccountController {

    private final AdminAccountService adminAccountService;

    /**
     * [WHAT] Hiển thị trang form tạo tài khoản địa phương (local account).
     * 
     * [WHY] Cần xác định chính xác ID của vai trò "admin" từ bảng Setting để gán mặc định cho form, 
     * đảm bảo tính nhất quán của dữ liệu khi tạo tài khoản quản trị mới.
     * 
     * [ANNOTATIONS]
     * - @GetMapping: Xử lý các HTTP GET request đến đường dẫn gốc của controller.
     * 
     * @param model Đối tượng Model của Spring để truyền dữ liệu xuống View (Thymeleaf).
     * @return Đường dẫn tới template "admin/accounts/form".
     */
    @GetMapping
    public String showAccountForm(Model model) {
        long adminRoleId = adminAccountService.getAllowedLocalLoginRoles().stream()
                .filter(s -> s.getValue() != null && "admin".equalsIgnoreCase(s.getValue()))
                .mapToLong(Setting::getSettingId)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Admin role setting not found."));
        model.addAttribute("localAccountRoleId", adminRoleId);
        return "admin/accounts/form";
    }

    /**
     * [WHAT] Xử lý yêu cầu tạo tài khoản mới.
     * 
     * [WHY] Cho phép quản trị viên đăng ký tài khoản cục bộ với thông tin đăng nhập và vai trò cụ thể. 
     * Hỗ trợ chuyển hướng linh hoạt sau khi thực hiện xong luồng xử lý.
     * 
     * [ANNOTATIONS]
     * - @PostMapping: Xử lý các HTTP POST request từ việc submit form.
     * - @RequestParam: Liên kết các tham số từ request (form data) vào các biến trong method.
     * 
     * @param username Tên đăng nhập của tài khoản mới.
     * @param password Mật khẩu của tài khoản mới.
     * @param roleId ID của vai trò sẽ được gán cho tài khoản.
     * @param redirectTo (Tùy chọn) URL để chuyển hướng đến sau khi xử lý thành công/thất bại.
     * @param redirectAttributes Đối tượng dùng để truyền flash attributes qua các lần chuyển hướng (redirect).
     * @return Chuỗi lệnh redirect tới URL mục tiêu hoặc trang quản lý mặc định.
     */
    @PostMapping
    public String createAccount(@RequestParam("username") String username,
                                @RequestParam("password") String password,
                                @RequestParam("roleId") Long roleId,
                                @RequestParam(name = "redirectTo", required = false) String redirectTo,
                                RedirectAttributes redirectAttributes) {
        try {
            adminAccountService.createLocalAccount(username, password, roleId);
            redirectAttributes.addFlashAttribute("successMessage", "Account created successfully.");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        if (redirectTo != null && !redirectTo.isBlank() && redirectTo.startsWith("/")) {
            return "redirect:" + redirectTo;
        }
        return "redirect:/admin/accounts";
    }
}
