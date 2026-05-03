package com.example.project.controller;

import com.example.project.entity.User;
import com.example.project.service.AdminAccountService;
import com.example.project.service.UserManagementService;
import com.example.project.util.ExcelUtils;
import org.springframework.lang.Nullable;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * [WHAT] Controller quản lý người dùng (User Management).
 * 
 * [WHY] Cung cấp các chức năng quản trị hệ thống tập trung bao gồm: liệt kê,
 * tạo mới, chỉnh sửa,
 * nhập dữ liệu từ Excel và quản lý tài khoản cục bộ cho nhiều vai trò (Admin,
 * Training, Teacher, Student).
 * 
 * [ANNOTATIONS]
 * - @Controller: Xử lý request web và trả về View.
 * - @RequestMapping: Đăng ký nhiều tiền tố URL cho phân hệ quản lý người dùng.
 * - @RequiredArgsConstructor: Inject các service phục vụ quản lý người dùng và
 * tài khoản admin.
 */
@Controller
@RequestMapping({ "/training-department/usermanagement", "/usermanagement" })
@RequiredArgsConstructor
public class UserManagementController {

    private final UserManagementService userManagementService;
    private final AdminAccountService adminAccountService;

    /**
     * [WHAT] Trang chủ của phân hệ quản lý người dùng, tự động điều hướng theo vai
     * trò.
     * 
     * @param authentication Thông tin xác thực người dùng hiện tại.
     * @return Redirect về danh mục quản lý phù hợp (ví dụ: Admin quản lý Admin, Đào
     *         tạo quản lý Giáo viên).
     */
    @GetMapping
    public String userManagementHome(Authentication authentication) {
        boolean admin = hasAuthority(authentication, "ROLE_ADMIN");
        boolean training = hasAuthority(authentication, "ROLE_TRAINING_DEPARTMENT");

        if (admin) {
            return "redirect:/training-department/usermanagement/admins";
        }
        if (training) {
            return "redirect:/training-department/usermanagement/teachers";
        }
        throw new org.springframework.security.access.AccessDeniedException("You do not have permission.");
    }

    // GET /training-department/usermanagement/{roleKey} — danh sách user phân trang
    // + search.
    // ensurePageAllowed check quyền. Load users + departments + roleContext.
    @GetMapping("/{roleKey}")
    public String listUsers(@PathVariable String roleKey,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size,
            Model model,
            Authentication authentication) {
        // [STEP 1] Đảm bảo người dùng có quyền xem trang quản lý của vai trò này
        ensurePageAllowed(roleKey, authentication);

        Pageable pageable = PageRequest.of(page, size);

        // Round 1 Failed: Tính năng search hoạt động không ổn định do search string
        // chưa được trim() và xử lý case-insensitive triệt để ở tầng Controller.
        // Fix: Đảm bảo search query được trim() và xử lý null an toàn trước khi gọi
        // Service.
        // [STEP 2] Lấy danh sách người dùng có phân trang và tìm kiếm (đã xử lý trim()
        // trong service)
        Page<User> userPage = userManagementService.getUsersByRole(roleKey, search, pageable);

        boolean admin = hasAuthority(authentication, "ROLE_ADMIN");
        boolean trainingDept = hasAuthority(authentication, "ROLE_TRAINING_DEPARTMENT");
        boolean showAddLocalAccount = ("admins".equals(roleKey) || "training-departments".equals(roleKey))
                && (admin || trainingDept);

        // [STEP 3] Đổ dữ liệu vào Model
        model.addAttribute("users", userPage.getContent());
        model.addAttribute("currentPage", page);
        model.addAttribute("totalPages", userPage.getTotalPages());
        model.addAttribute("totalElements", userPage.getTotalElements());
        model.addAttribute("pageSize", size);
        model.addAttribute("search", search);
        model.addAttribute("roleContext", userManagementService.resolveRoleContext(roleKey));
        model.addAttribute("allowedRoles", userManagementService.getAllowedRoleContexts(admin, trainingDept));
        model.addAttribute("isAdmin", admin);
        model.addAttribute("isTrainingDepartment", trainingDept);
        model.addAttribute("showAddLocalAccount", showAddLocalAccount);
        model.addAttribute("departments", userManagementService.listActiveDepartments());

        return "usermanagement/list";
    }

    /**
     * [WHAT] Tạo tài khoản cục bộ (Username/Password) cho nhân viên quản trị.
     * 
     * @param roleKey            Vai trò của tài khoản.
     * @param username           Tên đăng nhập.
     * @param password           Mật khẩu khởi tạo.
     * @param redirectTo         URL quay lại sau khi tạo.
     * @param authentication     Kiểm tra quyền thực hiện tác vụ.
     * @param redirectAttributes Thông báo thành công/lỗi.
     * @return Redirect về trang danh sách hoặc URL chỉ định.
     */
    @PostMapping("/{roleKey}/local-account")
    public String createLocalAccount(@PathVariable String roleKey,
            @RequestParam("username") String username,
            @RequestParam("password") String password,
            @RequestParam(name = "redirectTo", required = false) String redirectTo,
            Authentication authentication,
            RedirectAttributes redirectAttributes) {
        ensurePageAllowed(roleKey, authentication);
        ensureLocalAccountAllowed(roleKey, authentication);
        try {
            Long roleId = userManagementService.resolveRoleContext(roleKey).roleSetting().getSettingId();
            adminAccountService.createLocalAccount(username, password, roleId);
            redirectAttributes.addFlashAttribute("successMessage", "Account created successfully.");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        if (redirectTo != null && !redirectTo.isBlank() && redirectTo.startsWith("/")) {
            return "redirect:" + redirectTo;
        }
        return "redirect:/training-department/usermanagement/" + roleKey;
    }

    /**
     * [WHAT] Tạo mới thông tin người dùng (không kèm mật khẩu ngay lập tức).
     */
    @PostMapping("/{roleKey}/new")
    public String createUser(@PathVariable String roleKey,
            @RequestParam("fullName") String fullName,
            @RequestParam(name = "rollNumber", required = false) String rollNumber,
            @RequestParam("email") String email,
            @RequestParam(name = "departmentId", required = false) String departmentIdParam,
            RedirectAttributes redirectAttributes,
            Authentication authentication) {
        ensurePageAllowed(roleKey, authentication);
        try {
            Long departmentId = parseOptionalDepartmentId(departmentIdParam);
            userManagementService.createUser(roleKey, fullName, rollNumber, email, departmentId);
            redirectAttributes.addFlashAttribute("successMessage", "User created successfully.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/training-department/usermanagement/" + roleKey;
    }

    /**
     * [WHAT] Nhập danh sách người dùng hàng loạt từ file Excel.
     * 
     * [WHY] Tối ưu hóa quy trình khởi tạo dữ liệu học sinh hoặc giáo viên theo từng
     * đợt lớn.
     * 
     * @param file Đối tượng file Excel (.xlsx) được tải lên.
     * @return Redirect về danh sách kèm theo báo cáo chi tiết các dòng bị lỗi (nếu
     *         có).
     */
    @PostMapping("/{roleKey}/import")
    public String importExcel(@PathVariable String roleKey,
            @RequestParam("file") MultipartFile file,
            RedirectAttributes redirectAttributes,
            Authentication authentication) {
        ensurePageAllowed(roleKey, authentication);
        try {
            var result = userManagementService.importUsers(roleKey, file);
            if (result.errors().isEmpty()) {
                redirectAttributes.addFlashAttribute("successMessage",
                        "Import completed. Created " + result.success() + " users.");
            } else {
                // [STEP 1] Xây dựng thông điệp lỗi chi tiết cho từng hàng trong file Excel
                StringBuilder msg = new StringBuilder();
                msg.append("Import completed with ").append(result.failed()).append(" error(s). ");
                msg.append("Created ").append(result.success()).append(" users. ");
                if (result.errors().size() <= 10) {
                    msg.append("Errors: ");
                    for (var err : result.errors()) {
                        msg.append("Row ").append(err.row()).append(" [").append(err.field()).append("]: ")
                                .append(err.message()).append("; ");
                    }
                } else {
                    msg.append("First 10 errors: ");
                    for (int i = 0; i < 10; i++) {
                        var err = result.errors().get(i);
                        msg.append("Row ").append(err.row()).append(" [").append(err.field()).append("]: ")
                                .append(err.message()).append("; ");
                    }
                }
                redirectAttributes.addFlashAttribute("errorMessage", msg.toString());
            }
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/training-department/usermanagement/" + roleKey;
    }

    /**
     * [WHAT] Cung cấp file Excel mẫu để người dùng tải về và điền dữ liệu nhập
     * (Import).
     * 
     * @return ResponseEntity chứa mảng byte của file Excel và các header cấu hình
     *         tải file.
     */
    @GetMapping("/{roleKey}/template")
    public ResponseEntity<byte[]> downloadTemplate(@PathVariable String roleKey, Authentication authentication) {
        ensurePageAllowed(roleKey, authentication);
        try {
            // Lấy danh sách các phòng ban hoạt động để đưa vào dropdown trong file Excel
            // (nếu có)
            List<String> departments = userManagementService.listActiveDepartments().stream()
                    .map(d -> d.getValue())
                    .collect(Collectors.toList());

            byte[] template = ExcelUtils.generateUserTemplate(roleKey, departments);

            String filename = switch (roleKey) {
                case "teachers" -> "user_import_template_teachers.xlsx";
                case "students" -> "user_import_template_students.xlsx";
                case "admins" -> "user_import_template_admins.xlsx";
                case "training-departments" -> "user_import_template_training_departments.xlsx";
                default -> "user_import_template.xlsx";
            };

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(
                    MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
            headers.setContentDispositionFormData("attachment", filename);
            headers.setContentLength(template.length);

            return new ResponseEntity<>(template, headers, org.springframework.http.HttpStatus.OK);
        } catch (Exception e) {
            return ResponseEntity.badRequest().build();
        }
    }

    /**
     * [WHAT] Cập nhật thông tin chi tiết của một người dùng.
     */
    @PostMapping("/{roleKey}/{id}/edit")
    public String editUser(@PathVariable String roleKey,
            @PathVariable Long id,
            @RequestParam("fullName") String fullName,
            @RequestParam(name = "rollNumber", required = false) String rollNumber,
            @RequestParam("email") String email,
            @RequestParam(name = "deactivate", required = false, defaultValue = "false") boolean deactivate,
            @RequestParam(name = "departmentId", required = false) String departmentIdParam,
            RedirectAttributes redirectAttributes,
            Authentication authentication) {
        ensurePageAllowed(roleKey, authentication);
        try {
            Long departmentId = parseOptionalDepartmentId(departmentIdParam);
            userManagementService.updateUser(id, roleKey, fullName, rollNumber, email, deactivate, departmentId);
            redirectAttributes.addFlashAttribute("successMessage", "User updated successfully.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/training-department/usermanagement/" + roleKey;
    }

    /**
     * [WHAT] Ràng buộc quyền truy cập theo từng nhóm vai trò quản lý.
     */
    private void ensurePageAllowed(String roleKey, Authentication auth) {
        boolean admin = hasAuthority(auth, "ROLE_ADMIN");
        boolean training = hasAuthority(auth, "ROLE_TRAINING_DEPARTMENT");

        if (admin)
            return;
        if (training && ("teachers".equals(roleKey) || "students".equals(roleKey)
                || "training-departments".equals(roleKey))) {
            return;
        }

        throw new org.springframework.security.access.AccessDeniedException("You do not have permission.");
    }

    /**
     * [WHAT] Ràng buộc quyền tạo tài khoản cục bộ.
     */
    private void ensureLocalAccountAllowed(String roleKey, Authentication auth) {
        boolean admin = hasAuthority(auth, "ROLE_ADMIN");
        boolean training = hasAuthority(auth, "ROLE_TRAINING_DEPARTMENT");
        if (!"admins".equals(roleKey) && !"training-departments".equals(roleKey)) {
            throw new org.springframework.security.access.AccessDeniedException("You do not have permission.");
        }
        if ("admins".equals(roleKey) && !admin) {
            throw new org.springframework.security.access.AccessDeniedException("You do not have permission.");
        }
        if ("training-departments".equals(roleKey) && !(admin || training)) {
            throw new org.springframework.security.access.AccessDeniedException("You do not have permission.");
        }
    }

    /**
     * [WHAT] Kiểm tra quyền hạn của người dùng từ đối tượng Authentication.
     * [WHY] Dùng để phân tách logic xử lý cho Admin và bộ phận Đào tạo trong cùng
     * một Controller.
     */
    private boolean hasAuthority(Authentication auth, String authority) {
        if (auth == null)
            return false;
        Set<String> authorities = auth.getAuthorities().stream()
                .map(a -> a.getAuthority())
                .collect(Collectors.toSet());
        return authorities.contains(authority);
    }

    /**
     * [WHAT] Chuyển đổi ID phòng ban từ chuỗi sang Long một cách an toàn.
     */
    @Nullable
    private static Long parseOptionalDepartmentId(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid department.");
        }
    }
}
