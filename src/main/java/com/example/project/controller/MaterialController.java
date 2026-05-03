package com.example.project.controller;

import com.example.project.entity.Lesson;
import com.example.project.entity.Material;
import com.example.project.service.MaterialService;
import com.example.project.repository.MaterialRepository;
import com.example.project.repository.LessonRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.net.MalformedURLException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * [WHAT] Controller quản lý tài liệu học tập (Materials) bao gồm file tải lên và link YouTube.
 * 
 * [WHY] Cung cấp các chức năng lưu trữ, chia sẻ và tải về tài liệu liên quan đến từng bài học 
 * hoặc môn học cụ thể trong lớp học.
 * 
 * [ANNOTATIONS]
 * - @Controller: Xử lý request web.
 * - @RequestMapping("/materials"): Tiền tố cho các thao tác về tài liệu.
 */
@Controller
@RequestMapping("/materials")
public class MaterialController {

    private final MaterialService materialService;
    private final MaterialRepository materialRepository;
    private final LessonRepository lessonRepository;

    public MaterialController(MaterialService materialService,
                              MaterialRepository materialRepository,
                              LessonRepository lessonRepository) {
        this.materialService = materialService;
        this.materialRepository = materialRepository;
        this.lessonRepository = lessonRepository;
    }

    @Value("${app.upload.dir:uploads}")
    private String uploadDir;

    /**
     * [WHAT] Liệt kê tài liệu theo bài học và lớp học.
     * 
     * @param lessonId ID của bài học cần lấy tài liệu.
     * @param classId ID của lớp học hiện tại.
     * @param model Đối tượng Model để truyền danh sách tài liệu xuống View.
     * @return Tên template "materials/list" để hiển thị danh sách.
     */
    @GetMapping("/lesson/{lessonId}/class/{classId}")
    public String listMaterials(@PathVariable Long lessonId,
                               @PathVariable Long classId,
                               Model model) {

        List<Material> materials = materialService.getByLessonAndClass(lessonId, classId);

        model.addAttribute("materials", materials);
        model.addAttribute("lessonId", lessonId);
        model.addAttribute("classId", classId);

        return "materials/list";
    }

    /**
     * [WHAT] Xử lý tải file lên cho một bài học trong lớp.
     * 
     * @param lessonId ID của bài học được gắn tài liệu.
     * @param classId ID của lớp học thực hiện upload.
     * @param file Đối tượng MultipartFile chứa dữ liệu file người dùng tải lên.
     * @param redirectAttributes Dùng để truyền thông báo thành công hoặc lỗi sau khi redirect.
     * @return Redirect về trang danh sách tài liệu của bài học đó.
     */
    @PostMapping("/lesson/{lessonId}/class/{classId}/upload")
    public String uploadFile(@PathVariable Long lessonId,
                             @PathVariable Long classId,
                             @RequestParam("file") MultipartFile file,
                             RedirectAttributes redirectAttributes) {

        try {
            materialService.uploadFile(lessonId, classId, file);
            redirectAttributes.addFlashAttribute("successMessage", "Upload successful!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Upload failed: " + e.getMessage());
        }

        return "redirect:/materials/lesson/" + lessonId + "/class/" + classId;
    }

    /**
     * [WHAT] Thêm link YouTube vào tài liệu bài học.
     * 
     * @param lessonId ID bài học cần thêm video.
     * @param classId ID lớp học hiện tại.
     * @param youtubeUrl Đường dẫn URL từ YouTube.
     * @param redirectAttributes Thông báo kết quả cho người dùng.
     * @return Redirect về trang danh sách tài liệu.
     */
    @PostMapping("/lesson/{lessonId}/class/{classId}/youtube")
    public String addYoutube(@PathVariable Long lessonId,
                             @PathVariable Long classId,
                             @RequestParam("youtubeUrl") String youtubeUrl,
                             RedirectAttributes redirectAttributes) {

        try {
            materialService.addYoutubeLink(lessonId, classId, youtubeUrl);
            redirectAttributes.addFlashAttribute("successMessage", "Video added successfully!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }

        return "redirect:/materials/lesson/" + lessonId + "/class/" + classId;
    }

    /**
     * [WHAT] Xóa một tài liệu khỏi bài học.
     * 
     * @param materialId ID của tài liệu cần xóa.
     * @param lessonId ID bài học (phục vụ redirect).
     * @param classId ID lớp học (phục vụ redirect).
     * @param redirectAttributes Thông báo kết quả xóa.
     * @return Redirect về trang danh sách tài liệu.
     */
    @PostMapping("/{materialId}/delete")
    public String delete(@PathVariable Long materialId,
                         @RequestParam Long lessonId,
                         @RequestParam Long classId,
                         RedirectAttributes redirectAttributes) {

        materialService.delete(materialId);
        redirectAttributes.addFlashAttribute("successMessage", "Deleted successfully!");

        return "redirect:/materials/lesson/" + lessonId + "/class/" + classId;
    }

    /**
     * [WHAT] Xử lý yêu cầu tải xuống file tài liệu.
     * 
     * [WHY] Chuyển đổi đường dẫn vật lý trên server thành một Resource và thiết lập Header 
     * để trình duyệt hiểu là yêu cầu tải file về thay vì hiển thị trực tiếp.
     * 
     * @param filename Tên file vật lý cần tải trên server.
     * @return ResponseEntity chứa stream dữ liệu file và header "attachment".
     * @throws MalformedURLException nếu đường dẫn file không hợp lệ.
     */
    @GetMapping("/download/{filename:.+}")
    public ResponseEntity<Resource> download(@PathVariable String filename) throws MalformedURLException {

        Path filePath = Paths.get(uploadDir).resolve(filename).normalize();
        Resource resource = new UrlResource(filePath.toUri());

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(resource);
    }

    /**
     * [WHAT] Liệt kê tài liệu cấp độ Môn học (Subject).
     * 
     * [WHY] Cho phép xem toàn bộ tài liệu có thể truy cập được của một môn trong một lớp, 
     * không chỉ giới hạn ở một bài học duy nhất.
     * 
     * @param subjectId ID môn học cần lấy tài liệu.
     * @param classId ID lớp học liên quan.
     * @param model Model chứa danh sách tài liệu trả về.
     * @return Tên template "materials/list".
     */
    @GetMapping("/subject/{subjectId}/class/{classId}")
    public String listBySubjectAndClass(@PathVariable Long subjectId,
                                        @PathVariable Long classId,
                                        Model model) {

        List<Material> materials =
                materialRepository.findAccessibleBySubjectIdAndClassId(subjectId, classId);

        model.addAttribute("materials", materials);
        model.addAttribute("subjectId", subjectId);
        model.addAttribute("classId", classId);

        return "materials/list";
    }

    /**
     * [WHAT] Tải file lên cấp độ môn học.
     * 
     * [WHY] Tự động gán tài liệu này cho bài học đầu tiên của môn học nếu môn đó đã có nội dung, 
     * giúp giảm thao tác chọn bài học cụ thể cho giáo viên.
     * 
     * @param subjectId ID môn học mục tiêu.
     * @param classId ID lớp học hiện tại.
     * @param file File cần upload.
     * @param redirectAttributes Thông báo kết quả cho người dùng.
     * @return Redirect về trang tài liệu theo môn học.
     */
    @PostMapping("/subject/{subjectId}/class/{classId}/upload")
    public String uploadFileBySubject(@PathVariable Long subjectId,
                                     @PathVariable Long classId,
                                     @RequestParam("file") MultipartFile file,
                                     RedirectAttributes redirectAttributes) {

        try {
            // [STEP 1] Xác định bài học đầu tiên của môn học để làm vật chứa tài liệu
            List<Lesson> lessons = lessonRepository.findBySubject_IdOrderByLessonOrderAsc(subjectId);

            if (lessons.isEmpty()) {
                throw new RuntimeException("This subject does not have any lessons yet.");
            }

            // [STEP 2] Thực hiện upload cho bài học đầu tiên được tìm thấy
            materialService.uploadFile(lessons.get(0).getId(), classId, file);

            redirectAttributes.addFlashAttribute("successMessage", "Upload successful!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }

        return "redirect:/materials/subject/" + subjectId + "/class/" + classId;
    }

    /**
     * [WHAT] Thêm link YouTube cấp độ môn học.
     * 
     * @param subjectId ID môn học mục tiêu.
     * @param classId ID lớp học.
     * @param youtubeUrl Đường dẫn URL video.
     * @param redirectAttributes Thông báo kết quả.
     * @return Redirect về trang tài liệu theo môn học.
     */
    @PostMapping("/subject/{subjectId}/class/{classId}/youtube")
    public String addYoutubeBySubject(@PathVariable Long subjectId,
                                     @PathVariable Long classId,
                                     @RequestParam("youtubeUrl") String youtubeUrl,
                                     RedirectAttributes redirectAttributes) {

        try {
            List<Lesson> lessons = lessonRepository.findBySubject_IdOrderByLessonOrderAsc(subjectId);

            if (lessons.isEmpty()) {
                throw new RuntimeException("This subject does not have any lessons yet.");
            }

            materialService.addYoutubeLink(lessons.get(0).getId(), classId, youtubeUrl);

            redirectAttributes.addFlashAttribute("successMessage", "Video added successfully!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }

        return "redirect:/materials/subject/" + subjectId + "/class/" + classId;
    }
}
