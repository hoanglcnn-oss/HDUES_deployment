package com.example.project.controller;

import com.example.project.entity.Setting;
import com.example.project.service.SettingService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.stream.Collectors;

/**
 * [WHAT] Controller quản lý các thiết lập hệ thống (Settings).
 * 
 * [WHY] Cho phép quản trị viên cấu hình các tham số nền tảng như Vai trò (Roles), 
 * các loại thiết lập tùy chỉnh và trạng thái hoạt động của chúng thông qua giao diện trực quan.
 * 
 * [ANNOTATIONS]
 * - @Controller: Xử lý request web và trả về View.
 * - @RequestMapping("/admin/settings"): Tiền tố URL cho phân hệ cấu hình.
 * - @RequiredArgsConstructor: Hỗ trợ Dependency Injection cho SettingService.
 */
@Controller
@RequestMapping("/admin/settings")
@RequiredArgsConstructor
public class SettingController {

    private final SettingService settingService;

    /**
     * [WHAT] Hiển thị danh sách các thiết lập có phân trang và tìm kiếm.
     * 
     * @param type (Tùy chọn) Loại thiết lập cần lọc (ví dụ: ROLE, USER_STATUS).
     * @param search (Tùy chọn) Từ khóa tìm kiếm theo giá trị thiết lập.
     * @param page Số trang hiện tại (mặc định 0).
     * @param size Số lượng bản ghi trên mỗi trang (mặc định 10).
     * @param model Đối tượng chứa dữ liệu để hiển thị lên View.
     * @return Tên template "admin/settings/list" hiển thị danh sách thiết lập.
     */
    @GetMapping
    public String list(
            @RequestParam(name = "type", required = false) String type,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size,
            Model model) {

        // [STEP 1] Khởi tạo đối tượng phân trang, sắp xếp theo ID tăng dần
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "settingId"));
        
        // [STEP 2] Truy vấn dữ liệu từ service dựa trên bộ lọc
        Page<Setting> settingPage = settingService.findSettings(type, search, pageable);

        // [STEP 3] Đổ dữ liệu và thông tin phân trang vào Model cho Thymeleaf
        model.addAttribute("settings", settingPage.getContent());
        model.addAttribute("currentPage", page);
        model.addAttribute("totalPages", settingPage.getTotalPages());
        model.addAttribute("totalElements", settingPage.getTotalElements());    
        model.addAttribute("pageSize", size);
        model.addAttribute("search", search);
        model.addAttribute("typeFilter", type);
        model.addAttribute("settingTypes", SettingService.MANAGED_TYPES);
        model.addAttribute("typeLabels", SettingService.MANAGED_TYPES.stream()
                .collect(Collectors.toMap(SettingService.SettingTypeOption::code, SettingService.SettingTypeOption::label)));

        return "admin/settings/list";
    }

    /**
     * [WHAT] Hiển thị form tạo mới thiết lập.
     * 
     * @param type (Tùy chọn) Loại thiết lập được chọn sẵn trong form.
     * @param model Model chứa các thuộc tính khởi tạo cho form.
     * @return Tên template "admin/settings/form".
     */
    @GetMapping("/new")
    public String newForm(@RequestParam(name = "type", required = false) String type, Model model) {
        model.addAttribute("settingTypes", SettingService.CREATABLE_TYPES);
        model.addAttribute("isEdit", false);
        model.addAttribute("settingId", null);
        model.addAttribute("type", type);
        model.addAttribute("value", "");
        model.addAttribute("status", true);
        return "admin/settings/form";
    }

    /**
     * [WHAT] Hiển thị form chỉnh sửa thiết lập.
     * 
     * [WHY] Cần ngăn chặn việc chỉnh sửa trực tiếp các giá trị liên quan đến "ROLE" để tránh làm hỏng 
     * hệ thống phân quyền cốt lõi.
     * 
     * @param id ID của thiết lập cần sửa.
     * @param model Model truyền dữ liệu thiết lập hiện tại.
     * @param redirectAttributes Dùng để báo lỗi nếu truy cập vào thiết lập bị cấm sửa.
     * @return Tên template form hoặc redirect về danh sách nếu bị lỗi.
     */
    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        return settingService.findById(id)
                .map(s -> {
                    // [SAFETY CHECK] Kiểm tra nếu là thiết lập Role thì không cho sửa tại đây
                    if ("ROLE".equalsIgnoreCase(s.getType())) {
                        redirectAttributes.addFlashAttribute("errorMessage", "Role settings cannot be edited here.");
                        return "redirect:/admin/settings";
                    }
                    model.addAttribute("settingTypes", SettingService.CREATABLE_TYPES);
                    model.addAttribute("isEdit", true);
                    model.addAttribute("settingId", s.getSettingId());
                    model.addAttribute("type", s.getType());
                    model.addAttribute("value", s.getValue());
                    model.addAttribute("status", s.getStatus() != null ? s.getStatus() : true);
                    return "admin/settings/form";
                })
                .orElseGet(() -> {
                    redirectAttributes.addFlashAttribute("errorMessage", "Setting not found.");
                    return "redirect:/admin/settings";
                });
    }

    /**
     * [WHAT] Lưu (Tạo mới hoặc Cập nhật) thiết lập.
     * 
     * @param id ID của thiết lập (null nếu tạo mới).
     * @param type Loại thiết lập (ví dụ: STATUS).
     * @param value Giá trị hiển thị của thiết lập.
     * @param active Trạng thái kích hoạt (mặc định false).
     * @param redirectAttributes Thông báo kết quả sau khi lưu.
     * @return Redirect về trang danh sách thiết lập.
     */
    @PostMapping
    public String save(
            @RequestParam(name = "id", required = false) Long id,
            @RequestParam("type") String type,
            @RequestParam("value") String value,
            @RequestParam(name = "active", defaultValue = "false") boolean active,
            RedirectAttributes redirectAttributes) {
        try {
            if (id != null) {
                // [STEP 1] Nếu có ID -> Cập nhật thiết lập hiện có
                settingService.update(id, type, value, active);
                redirectAttributes.addFlashAttribute("successMessage", "Setting updated successfully.");
            } else {
                // [STEP 2] Nếu không có ID -> Tạo thiết lập mới
                settingService.create(type, value, active);
                redirectAttributes.addFlashAttribute("successMessage", "Setting created successfully.");
            }
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/settings";
    }
}
