package com.example.project.controller;

import com.example.project.entity.Subject;
import com.example.project.service.SubjectService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * [WHAT] Controller quản lý thực thể Môn học (Subject).
 * 
 * [WHY] Cung cấp các chức năng CRUD cho danh mục môn học, hỗ trợ tìm kiếm,
 * phân trang và điều hướng đến các bài học liên quan của từng môn.
 * 
 * [ANNOTATIONS]
 * - @Controller: Xử lý request web và trả về các template Thymeleaf.
 * - @RequestMapping("/training/subjects"): Tiền tố URL cho phân hệ quản lý môn
 * học của bộ phận đào tạo.
 * - @RequiredArgsConstructor: Tự động inject SubjectService thông qua
 * constructor.
 */
@Controller
@RequestMapping("/training/subjects")
@RequiredArgsConstructor
public class SubjectController {
    private final SubjectService subjectService;

    /**
     * [WHAT] Hiển thị danh sách môn học có bộ lọc tìm kiếm và phân trang.
     * 
     * @param search Từ khóa tìm kiếm theo tên hoặc mã môn học.
     * @param status Trạng thái hoạt động (true/false) của môn học.
     * @param page   Số trang hiện tại (mặc định 0).
     * @param size   Số lượng bản ghi trên một trang (mặc định 10).
     * @param model  Đối tượng chứa dữ liệu để truyền xuống View.
     * @return Tên template "training/subjects/list" hiển thị danh sách.
     */
    @GetMapping
    public String listSubjects(
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "status", required = false) Boolean status,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size,
            Model model) {

        // [STEP 1] Tạo đối tượng phân trang
        Pageable pageable = PageRequest.of(page, size);

        // [STEP 2] Truy vấn dữ liệu từ service dựa trên search và status
        Page<Subject> subjectPage = subjectService.getAllSubjects(search, status, pageable);

        // [STEP 3] Đổ dữ liệu vào Model cho giao diện
        model.addAttribute("subjects", subjectPage.getContent());
        model.addAttribute("currentPage", page);
        model.addAttribute("totalPages", subjectPage.getTotalPages());
        model.addAttribute("search", search);
        model.addAttribute("status", status != null ? status.toString() : "");
        model.addAttribute("activeMenu", "subjects");

        return "training/subjects/list";
    }

    /**
     * [WHAT] Hiển thị form tạo mới môn học.
     * 
     * @param model Model để khởi tạo đối tượng Subject trống.
     * @return Tên template "training/subjects/form".
     */
    @GetMapping("/new")
    public String showCreateForm(Model model) {
        model.addAttribute("subject", new Subject());
        model.addAttribute("activeMenu", "subjects");
        return "training/subjects/form";
    }

    /**
     * [WHAT] Xử lý lưu (tạo mới hoặc cập nhật) thông tin môn học.
     * 
     * [WHY] Sử dụng Validation để kiểm tra dữ liệu đầu vào. Cần bắt ngoại lệ trùng
     * mã môn học
     * để thông báo lỗi cụ thể cho người dùng tại trường 'code'.
     * 
     * [ANNOTATIONS]
     * - @Valid: Kích hoạt kiểm tra ràng buộc (constraints) trên đối tượng Subject.
     * - @ModelAttribute: Liên kết form data với đối tượng Subject.
     * 
     * @param subject            Đối tượng môn học chứa thông tin từ form.
     * @param result             Chứa kết quả của quá trình validation.
     * @param redirectAttributes Dùng để truyền thông báo thành công sau khi
     *                           redirect.
     * @param model              Model dùng để trả lại dữ liệu form nếu có lỗi xảy
     *                           ra.
     * @return Redirect về danh sách nếu thành công, hoặc trả lại form nếu có lỗi dữ
     *         liệu.
     */
    @PostMapping
    public String saveSubject(
            @Valid @ModelAttribute("subject") Subject subject,
            BindingResult result,
            RedirectAttributes redirectAttributes,
            Model model) {

        // [STEP 1] Kiểm tra lỗi validation cơ bản (NotNull, Size,...)
        if (result.hasErrors()) {
            model.addAttribute("activeMenu", "subjects");
            return "training/subjects/form";
        }

        try {
            boolean isCreate = subject.getId() == null;
            // [STEP 2] Gọi service để thực hiện logic lưu trữ
            subjectService.saveSubject(subject);

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    isCreate ? "Subject created successfully." : "Subject updated successfully.");
            return "redirect:/training/subjects";

        } catch (IllegalArgumentException e) {
            // [STEP 3] Xử lý lỗi nghiệp vụ (ví dụ: trùng mã môn học)
            String errorMessage = e.getMessage();
            result.rejectValue("code", "duplicate", errorMessage != null ? errorMessage : "Subject ID already exists.");
            model.addAttribute("activeMenu", "subjects");
            return "training/subjects/form";
        }
    }

    /**
     * [WHAT] Hiển thị form chỉnh sửa môn học hiện có.
     * 
     * @param id    ID của môn học cần chỉnh sửa.
     * @param model Model chứa dữ liệu môn học tìm được.
     * @return Tên template form chỉnh sửa.
     */
    @GetMapping("/edit/{id}")
    public String showEditForm(@PathVariable Long id, Model model) {
        Subject subject = subjectService.getSubjectById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid subject Id:" + id));
        model.addAttribute("subject", subject);
        model.addAttribute("activeMenu", "subjects");
        return "training/subjects/form";
    }

    /**
     * [WHAT] Xóa một môn học.
     * 
     * @param id                 ID của môn học cần xóa.
     * @param redirectAttributes Truyền thông báo kết quả thực hiện.
     * @return Redirect về trang danh sách môn học.
     */
    @PostMapping("/delete/{id}")
    public String deleteSubject(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            subjectService.deleteSubject(id);
            redirectAttributes.addFlashAttribute("successMessage", "Subject deleted successfully.");
        } catch (IllegalStateException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Unable to delete this subject right now. Please try again.");
        }
        return "redirect:/training/subjects";
    }

    /**
     * [WHAT] Điều hướng đến trang danh sách bài học của một môn cụ thể.
     * 
     * @param id ID của môn học.
     * @return Redirect sang canonical URL quản lý bài học kèm subjectId.
     */
    @GetMapping("/{id}/lessons")
    public String showLessons(@PathVariable Long id) {
        return "redirect:/training/manage-lessons?subjectId=" + id;
    }

    /**
     * [WHAT] Điều hướng đến form tạo bài học mới cho môn học này.
     * 
     * @param id ID của môn học mẹ.
     * @return Redirect tới form tạo bài học.
     */
    @GetMapping("/{id}/lessons/create")
    public String showCreateLessonForm(@PathVariable Long id) {
        return "redirect:/training/manage-lessons/new?subjectId=" + id;
    }
}