package com.example.project.controller;

import com.example.project.entity.Lesson;
import com.example.project.service.LessonService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.ui.Model;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * [WHAT] Controller xử lý các yêu cầu liên quan đến Bài học (Lesson).
 * 
 * [WHY] Cung cấp các endpoint điều hướng cho việc quản lý bài học. Hiện tại chủ yếu đóng vai trò 
 * trung chuyển (redirect) sang controller quản lý bài học chính quy hơn để đảm bảo tính nhất quán của URL.
 * 
 * [ANNOTATIONS]
 * - @Controller: Đánh dấu class xử lý các yêu cầu web và trả về View.
 * - @RequestMapping("/training/lessons"): Tiền tố URL cho phân hệ quản lý bài học.
 */
@Controller
@RequestMapping("/training/lessons")
public class LessonController {

    private final LessonService lessonService;

    public LessonController(LessonService lessonService) {
        this.lessonService = lessonService;
    }

    /**
     * [WHAT] Điều hướng đến trang danh sách bài học theo môn học.
     * 
     * @param subjectId ID của môn học cần xem danh sách bài học.
     * @return Lệnh redirect sang canonical URL của trang quản lý bài học.
     */
    @GetMapping("/subject/{subjectId}")
    public String listLessons(@PathVariable Long subjectId) {
        return "redirect:/training/manage-lessons?subjectId=" + subjectId;
    }

    /**
     * [WHAT] Điều hướng đến form tạo mới bài học.
     * 
     * @param subjectId ID của môn học mà bài học mới sẽ thuộc về.
     * @return Lệnh redirect tới form tạo mới bài học kèm subjectId.
     */
    @GetMapping("/subject/{subjectId}/new")
    public String showCreateForm(@PathVariable Long subjectId) {
        return "redirect:/training/manage-lessons/new?subjectId=" + subjectId;
    }

    /**
     * [WHAT] Điều hướng đến form chỉnh sửa bài học.
     * 
     * @param id ID của bài học cần chỉnh sửa.
     * @return Lệnh redirect tới form chỉnh sửa bài học.
     */
    @GetMapping("/{id}/edit")
    public String showEditForm(@PathVariable Long id) {
        return "redirect:/training/manage-lessons/" + id + "/edit";
    }

    /**
     * [WHAT] Xử lý yêu cầu xóa bài học.
     * 
     * [WHY] Cần thực hiện xóa thực thể và thông báo kết quả cho người dùng, đồng thời chuyển hướng 
     * về đúng danh sách bài học của môn học tương ứng.
     * 
     * @param lessonId ID của bài học cần xóa.
     * @param redirectAttributes Truyền thông điệp thành công/thất bại sau khi redirect.
     * @return Redirect về trang danh sách bài học của môn học mẹ (sau khi đã xác định được subjectId).
     */
    @PostMapping("/{lessonId}/delete")
    public String deleteLesson(@PathVariable Long lessonId,
                              RedirectAttributes redirectAttributes) {
        try {
            // [STEP 1] Lấy thông tin bài học trước khi xóa để xác định ID môn học mẹ
            Lesson lesson = lessonService.getLessonById(lessonId)
                    .orElseThrow(() -> new IllegalArgumentException("Invalid lesson"));

            Long subjectId = lesson.getSubject().getId();

            // [STEP 2] Thực hiện xóa bài học qua service
            lessonService.deleteLesson(lessonId);

            redirectAttributes.addFlashAttribute("successMessage", "Lesson deleted successfully!");

            // [STEP 3] Quay lại danh sách bài học của môn đó
            return "redirect:/training/lessons/subject/" + subjectId;

        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/training/lessons";
        }
    }
}
