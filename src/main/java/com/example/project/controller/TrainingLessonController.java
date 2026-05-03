package com.example.project.controller;

import com.example.project.entity.Lesson;
import com.example.project.entity.Material;
import com.example.project.entity.Subject;
import com.example.project.repository.MaterialRepository;
import com.example.project.service.LessonService;
import com.example.project.service.SubjectService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.beans.factory.annotation.Value;
import java.nio.file.*;
import java.util.Objects;
import java.util.UUID;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * [WHAT] Controller chính quy để quản lý nội dung bài học (Lessons) cho bộ phận đào tạo.
 * 
 * [WHY] Cung cấp giao diện quản lý tập trung cho bài học theo từng môn học, bao gồm các tính năng 
 * tạo bài học tự động tăng số thứ tự, quản lý tài liệu học tập và video YouTube.
 * 
 * [ANNOTATIONS]
 * - @Controller: Xử lý request web.
 * - @RequestMapping("/training/manage-lessons"): Endpoint chính của phân hệ quản lý bài học.
 * - @RequiredArgsConstructor: Inject các service và repository phụ thuộc.
 */
@Controller
@RequestMapping("/training/manage-lessons")
@RequiredArgsConstructor
public class TrainingLessonController {
    private static final Pattern LESSON_TITLE_PREFIX_PATTERN = Pattern
            .compile("^\\s*Lesson\\s+(\\d+)\\s*[-:–—]?\\s*(.*)$", Pattern.CASE_INSENSITIVE);

    private final SubjectService subjectService;
    private final LessonService lessonService;
    private final MaterialRepository materialRepository;
    
    @Value("${app.upload.dir:uploads}")
    private String uploadDir;

    /**
     * [WHAT] Hiển thị giao diện quản lý danh sách bài học.
     * 
     * @param subjectId (Tùy chọn) ID của môn học cần lọc danh sách bài học.
     * @param model Model chứa danh sách môn học (để hiển thị dropdown) và danh sách bài học kết quả.
     * @return Tên template "training/lesson-list".
     */
    @GetMapping
    public String manageLessons(
            @RequestParam(name = "subjectId", required = false) Long subjectId,
            Model model) {
        model.addAttribute("activeMenu", "lessons");

        // [STEP 1] Lấy danh sách tất cả các môn học để người dùng chọn từ dropdown
        List<Subject> subjects = subjectService.getAllSubjects(null, Pageable.unpaged()).getContent();
        model.addAttribute("subjects", subjects);
        model.addAttribute("selectedSubjectId", subjectId);

        // [STEP 2] Nếu có chọn môn học -> Lấy danh sách bài học tương ứng
        if (subjectId != null) {
            Subject subject = subjectService.getSubjectById(subjectId).orElse(null);
            if (subject != null) {
                List<Lesson> lessons = lessonService.getLessonsBySubjectId(subjectId);
                model.addAttribute("subject", subject);
                model.addAttribute("lessons", lessons);
            } else {
                model.addAttribute("lessons", Collections.emptyList());
            }
        } else {
            model.addAttribute("lessons", Collections.emptyList());
        }

        return "training/lesson-list";
    }

    /**
     * [WHAT] Hiển thị form tạo mới bài học cho một môn học cụ thể.
     * 
     * [WHY] Tự động hóa việc gợi ý số thứ tự bài học (Order) dựa trên các bài học hiện có của môn học.
     * 
     * @param subjectId ID của môn học mẹ.
     * @param redirectAttributes Dùng để thông báo nếu chưa chọn môn học.
     * @param model Model chứa đối tượng draft bài học.
     * @return Tên template form bài học.
     */
    @GetMapping("/new")
    public String newLesson(
            @RequestParam(name = "subjectId", required = false) Long subjectId,
            RedirectAttributes redirectAttributes,
            Model model) {
        // [SAFETY CHECK] Phải chọn môn học trước khi tạo bài học
        if (subjectId == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Please choose a subject before creating a lesson.");
            return "redirect:/training/manage-lessons";
        }
        Subject subject = subjectService.getSubjectById(subjectId).orElse(null);
        if (subject == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Subject not found.");
            return "redirect:/training/manage-lessons";
        }
        
        // [STEP 1] Xây dựng bản nháp bài học với số thứ tự tự động tăng
        Lesson draftLesson = lessonService.buildNextLessonDraft(subject);
        
        model.addAttribute("lesson", draftLesson);
        model.addAttribute("titleSuffix", "");
        model.addAttribute("subject", subject);
        model.addAttribute("selectedSubjectId", subjectId);
        model.addAttribute("activeMenu", "lessons");
        return "training/lesson-form";
    }

    /**
     * [WHAT] Xử lý lưu thông tin bài học (Tạo mới hoặc Cập nhật).
     * 
     * [WHY] Kết hợp thông tin số thứ tự và hậu tố tiêu đề (titleSuffix) để tạo thành tên bài học hoàn chỉnh 
     * (ví dụ: "Lesson 1 - Introduction").
     * 
     * @param subjectId ID môn học mẹ.
     * @param titleSuffix Phần mô tả thêm cho tiêu đề bài học.
     * @param lesson Đối tượng bài học chứa dữ liệu từ form.
     * @param redirectAttributes Truyền thông báo kết quả.
     * @return Redirect về trang danh sách bài học của môn học đó.
     */
    @PostMapping("/save")
    public String saveLesson(
            @RequestParam(name = "subjectId") Long subjectId,
            @RequestParam(name = "titleSuffix", required = false) String titleSuffix,
            @ModelAttribute Lesson lesson,
            RedirectAttributes redirectAttributes) {
        
        // [STEP 1] Xác thực môn học mẹ
        Subject subject = subjectService.getSubjectById(subjectId).orElse(null);
        if (subject == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Subject not found.");
            return "redirect:/training/manage-lessons";
        }

        try {
            // [STEP 2] Chuẩn hóa tiêu đề bài học theo định dạng "Lesson [Order] - [Suffix]"
            lesson.setSubject(subject);
            String suffix = titleSuffix == null ? "" : titleSuffix.trim();
            int order = lesson.getLessonOrder() == null ? 1 : lesson.getLessonOrder();
            String fullTitle = suffix.isBlank()
                    ? ("Lesson " + order)
                    : ("Lesson " + order + " - " + suffix);
            lesson.setTitle(fullTitle);

            // [STEP 3] Thực hiện lưu (Update hoặc Create)
            if (lesson.getId() != null) {
                lessonService.updateLesson(lesson.getId(),
                        lesson.getTitle(), lesson.getDescription(), null, lesson.getStatus(),
                        lesson.getOverviewVideoUrl());
                redirectAttributes.addFlashAttribute("successMessage", "Lesson updated successfully!");
            } else {
                lessonService.createLesson(lesson);
                redirectAttributes.addFlashAttribute("successMessage", "Lesson created successfully!");
            }
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/training/manage-lessons?subjectId=" + subjectId;
    }

    /**
     * [WHAT] Hiển thị form chỉnh sửa bài học.
     * 
     * @param lessonId ID bài học cần sửa.
     * @return Tên template form chỉnh sửa.
     */
    @GetMapping("/{lessonId}/edit")
    public String editLesson(@PathVariable Long lessonId, Model model) {
        Lesson lesson = lessonService.getLessonById(lessonId).orElse(null);
        if (lesson == null) {
            return "redirect:/training/manage-lessons";
        }
        // Tách titleSuffix để người dùng sửa đổi dễ dàng
        model.addAttribute("titleSuffix", extractTitleSuffix(lesson.getTitle(), lesson.getLessonOrder()));
        model.addAttribute("lesson", lesson);
        model.addAttribute("subject", lesson.getSubject());
        model.addAttribute("selectedSubjectId", lesson.getSubject().getId());
        model.addAttribute("activeMenu", "lessons");
        return "training/lesson-form";
    }

    /**
     * [WHAT] Xóa bài học.
     * 
     * @param lessonId ID bài học.
     * @param subjectId ID môn học (để redirect về đúng danh sách).
     * @return Redirect về trang danh sách bài học.
     */
    @PostMapping("/{lessonId}/delete")
    public String deleteLesson(
            @PathVariable Long lessonId,
            @RequestParam(name = "subjectId") Long subjectId,
            RedirectAttributes redirectAttributes) {
        try {
            lessonService.deleteLesson(lessonId);
            redirectAttributes.addFlashAttribute("successMessage", "Lesson deleted successfully!");
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/training/manage-lessons?subjectId=" + subjectId;
    }

    /**
     * [WHAT] Thêm tài liệu học tập chung cho một bài học.
     * 
     * [WHY] Hỗ trợ cả việc tải file lên hệ thống vật lý của server và lưu trữ link video YouTube. 
     * Tài liệu này được coi là tài liệu "chính quy" (official) không gắn với một lớp học cụ thể nào (classRoom = null).
     * 
     * @param lessonId ID bài học.
     * @param file (Tùy chọn) File đính kèm.
     * @param videoUrl (Tùy chọn) Link YouTube.
     * @param subjectId ID môn học (phục vụ redirect).
     * @return Redirect về trang quản lý.
     */
    @PostMapping("/{lessonId}/materials/add")
    public String addMaterial(
            @PathVariable Long lessonId,
            @RequestParam(name = "file", required = false) MultipartFile file,
            @RequestParam(name = "videoUrl", required = false) String videoUrl,
            @RequestParam(name = "subjectId") Long subjectId,
            RedirectAttributes redirectAttributes) {
        try {
            Lesson lesson = lessonService.getLessonById(lessonId).orElse(null);
            if (lesson == null) {
                redirectAttributes.addFlashAttribute("errorMessage", "Lesson not found.");
                return "redirect:/training/manage-lessons?subjectId=" + subjectId;
            }

            boolean hasFile = file != null && !file.isEmpty();
            boolean hasVideo = videoUrl != null && !videoUrl.isBlank();

            if (!hasFile && !hasVideo) {
                redirectAttributes.addFlashAttribute("errorMessage", "Please upload a file or enter a YouTube link.");
                return "redirect:/training/manage-lessons?subjectId=" + subjectId;
            }

            // [STEP 1] Xử lý lưu trữ file vật lý nếu có
            if (hasFile) {
                Path uploadPath = Paths.get(uploadDir);
                if (!Files.exists(uploadPath)) Files.createDirectories(uploadPath);
                
                String originalName = file.getOriginalFilename();
                String savedName = UUID.randomUUID() + "_" + originalName;
                Files.copy(file.getInputStream(), uploadPath.resolve(savedName), StandardCopyOption.REPLACE_EXISTING);

                Material material = new Material();
                material.setLesson(lesson);
                material.setFileName(originalName);
                material.setFileUrl("/uploads/" + savedName);
                material.setType("file");
                materialRepository.save(material);
            }

            // [STEP 2] Xử lý lưu trữ link video YouTube nếu có
            if (hasVideo) {
                lessonService.normalizeYouTubeUrlOrThrow(videoUrl);
                Material material = new Material();
                material.setLesson(lesson);
                material.setVideoUrl(videoUrl.trim());
                material.setFileName("YouTube Video");
                material.setType("youtube");
                materialRepository.save(material);
            }

            redirectAttributes.addFlashAttribute("successMessage", "Material added successfully!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Error: " + e.getMessage());
        }
        return "redirect:/training/manage-lessons?subjectId=" + subjectId;
    }

    /**
     * [WHAT] Xóa tài liệu học tập chung.
     * 
     * @param lessonId ID bài học liên quan.
     * @param materialId ID tài liệu cần xóa.
     * @param subjectId ID môn học (phục vụ redirect).
     * @return Redirect về danh sách bài học.
     */
    @PostMapping("/{lessonId}/materials/{materialId}/delete")
    public String deleteMaterial(
            @PathVariable Long lessonId,
            @PathVariable Long materialId,
            @RequestParam(name = "subjectId") Long subjectId,
            RedirectAttributes redirectAttributes) {
        try {
            materialRepository.deleteById(Objects.requireNonNull(materialId));
            redirectAttributes.addFlashAttribute("successMessage", "Material deleted successfully!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Failed to delete material: " + e.getMessage());
        }
        return "redirect:/training/manage-lessons?subjectId=" + subjectId;
    }

    /**
     * [WHAT] Helper tách phần hậu tố mô tả từ tiêu đề bài học.
     * 
     * @param title Tiêu đề gốc (ví dụ: "Lesson 1 - Intro").
     * @param lessonOrder Số thứ tự bài học.
     * @return Chuỗi mô tả sau dấu gạch ngang (ví dụ: "Intro").
     */
    private String extractTitleSuffix(String title, Integer lessonOrder) {
        if (title == null) return "";
        Matcher matcher = LESSON_TITLE_PREFIX_PATTERN.matcher(title);
        if (matcher.matches()) {
            return matcher.group(2) == null ? "" : matcher.group(2).trim();
        }
        if (lessonOrder != null) {
            String normalized = title.trim();
            String prefix = "lesson " + lessonOrder;
            if (normalized.toLowerCase().startsWith(prefix)) {
                return normalized.substring(prefix.length()).replaceFirst("^\\s*[-:–—]?\\s*", "").trim();
            }
        }
        return title.trim();
    }
}
