package com.example.project.controller;

import com.example.project.entity.ClassRoom;
import com.example.project.entity.Lesson;
import com.example.project.entity.Material;
import com.example.project.entity.Assignment;
import com.example.project.entity.Setting;
import com.example.project.entity.Subject;
import com.example.project.entity.User;
import com.example.project.entity.ClassSubjectTeacher;
import com.example.project.entity.Quiz;
import com.example.project.repository.AssignmentRepository;
import com.example.project.repository.MaterialRepository;
import com.example.project.repository.QuizRepository;
import com.example.project.repository.QuizResultRepository;
import com.example.project.repository.SubmissionRepository;
import com.example.project.repository.UserRepository;
import com.example.project.service.ClassRoomService;
import com.example.project.service.ClassSubjectTeacherService;
import com.example.project.service.LessonService;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.dao.DataIntegrityViolationException;

import java.io.IOException;
import java.time.LocalDateTime;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * [WHAT] Controller quản lý các lớp học và nội dung giảng dạy dành cho Giáo viên.
 * 
 * [WHY] Cung cấp giao diện cho giáo viên quản lý danh sách lớp được phân công, các bài học, 
 * tài liệu học tập, bài tập (Assignment) và bài trắc nghiệm (Quiz) trong từng lớp cụ thể.
 * 
 * [ANNOTATIONS]
 * - @Controller: Đánh dấu class xử lý các yêu cầu web và trả về View.
 * - @RequestMapping("/teacher/classes"): Tiền tố URL cho tất cả các tính năng quản lý lớp của giáo viên.
 * - @RequiredArgsConstructor: Tự động tạo constructor để inject các Repository và Service cần thiết.
 */
@Controller
@RequestMapping("/teacher/classes")
@RequiredArgsConstructor
public class TeacherClassController {

    /**
     * [WHAT] Record chứa dữ liệu hiển thị cho một môn học trong danh sách lớp của giáo viên.
     * [WHY] Gom nhóm các thông tin thống kê (số bài học, sinh viên, bài chưa chấm) để hiển thị nhanh trên Dashboard.
     */
    private record ClassSubjectView(
            Long classId,
            String classCode,
            Long subjectId,
            String subjectName,
            String teacherName,
            String semesterValue,
            int lessonCount,
            int studentCount,
            int pendingGradingCount,
            String deadlineLabel,
            String deadlineCss
    ) {
        /**
         * [WHAT] Tạo nhãn hiển thị kết hợp mã lớp và tên môn học.
         * @return Chuỗi định dạng "MãLớp - TênMôn" hoặc chỉ "MãLớp".
         */
        private String displayLabel() {
            return subjectName != null && !subjectName.isBlank()
                    ? classCode + " - " + subjectName
                    : classCode;
        }
    }

    private final ClassRoomService classRoomService;
    private final ClassSubjectTeacherService classSubjectTeacherService;
    private final LessonService lessonService;
    private final MaterialRepository materialRepository;
    private final AssignmentRepository assignmentRepository;
    private final QuizRepository quizRepository;
    private final QuizResultRepository quizResultRepository;
    private final UserRepository userRepository;
    private final SubmissionRepository submissionRepository;

    /**
     * [WHAT] Thư mục lưu trữ file tài liệu được tải lên.
     */
    @Value("${app.upload.dir:uploads}")
    private String uploadDir;

    /**
     * [WHAT] Phân giải ID học kỳ dựa trên lựa chọn của người dùng hoặc mặc định hệ thống.
     * 
     * @param rawSemesterId Chuỗi ID nhận từ request.
     * @param latestSemester Học kỳ mới nhất hiện có trong hệ thống (fallback).
     * @return ID học kỳ kiểu Long hoặc null.
     */
    private static Long resolveSelectedSemesterId(String rawSemesterId, Setting latestSemester) {
        if (rawSemesterId == null) {
            return latestSemester != null ? latestSemester.getSettingId() : null;
        }
        String trimmed = rawSemesterId.trim();
        if (trimmed.isBlank()) {
            return latestSemester != null ? latestSemester.getSettingId() : null;
        }
        try {
            return Long.valueOf(trimmed);
        } catch (NumberFormatException e) {
            return latestSemester != null ? latestSemester.getSettingId() : null;
        }
    }

    /**
     * [WHAT] Bổ sung cờ vai trò phát triển vào Model nếu đang trong chế độ giả lập.
     */
    private void addDevRoleFlags(Model model, HttpSession session) {
        String devRole = (String) session.getAttribute("dev_role");
        if (devRole != null) {
            model.addAttribute("role", devRole);
        }
    }

    /**
     * [WHAT] Kiểm tra trạng thái hoạt động của lớp học và thực hiện redirect nếu lớp đã đóng.
     * 
     * @param classRoom Thực thể lớp học cần kiểm tra.
     * @param redirectAttributes Dùng để báo lỗi cho người dùng.
     * @return Chuỗi lệnh redirect hoặc null nếu lớp vẫn hoạt động.
     */
    private String redirectIfInactiveTrainingClass(ClassRoom classRoom, RedirectAttributes redirectAttributes) {
        if (classRoomService.isActiveClass(classRoom)) {
            return null;
        }
        redirectAttributes.addFlashAttribute("errorMessage", "This class is inactive.");
        return "redirect:/teacher/classes";
    }

    /**
     * [WHAT] Lấy thông tin người dùng hiện tại đang đăng nhập.
     * 
     * [WHY] Hỗ trợ đa dạng phương thức xác thực: Local User, OAuth2, và DevLogin (qua session).
     * 
     * @param session Session hiện tại.
     * @return Thực thể User tương ứng hoặc null.
     */
    private User getCurrentUser(HttpSession session) {
        // [STEP 1] Kiểm tra xác thực qua Spring Security (Local/OAuth2)
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof User user) {
            return user;
        }
        if (auth != null && auth.getPrincipal() instanceof OAuth2User oauth2User) {
            String email = oauth2User.getAttribute("email");
            if (email != null && !email.isBlank()) {
                return userRepository.findByEmailIgnoreCase(email.trim()).orElse(null);
            }
        }
        if (auth != null && auth.getPrincipal() instanceof UserDetails userDetails) {
            return userRepository.findByUsername(userDetails.getUsername()).orElse(null);
        }

        // [STEP 2] Fallback kiểm tra xác thực qua DevLogin lưu trong session
        Long userId = (Long) session.getAttribute("dev_user_id");
        if (userId != null) {
            return userRepository.findById(userId).orElse(null);
        }
        return null;
    }

    /**
     * [WHAT] Hiển thị danh sách các lớp học mà giáo viên hiện tại đang phụ trách giảng dạy.
     * 
     * @param semesterId (Tùy chọn) ID của học kỳ để lọc danh sách lớp.
     * @param model Đối tượng truyền dữ liệu.
     * @param session Session hiện tại.
     * @return Tên template "teacher/classes/list".
     */
    @GetMapping
    public String listClasses(@RequestParam(name = "semesterId", required = false) String semesterId, Model model, HttpSession session) {
        // [STEP 1] Thiết lập các cờ vai trò phát triển
        addDevRoleFlags(model, session);
        User teacher = getCurrentUser(session);

        // [STEP 2] Xác định học kỳ đang chọn để lọc
        List<Setting> semesters = classRoomService.getActiveSemesters();
        Setting latestSemester = classRoomService.getLatestSemester().orElse(null);
        final Long selectedSemesterId = resolveSelectedSemesterId(semesterId, latestSemester);
        Setting currentSemester = selectedSemesterId != null
                ? semesters.stream()
                    .filter(s -> s.getSettingId() != null && s.getSettingId().equals(selectedSemesterId))
                    .findFirst()
                    .orElse(null)
                : null;

        model.addAttribute("semesters", semesters);
        model.addAttribute("selectedSemesterId", selectedSemesterId);
        model.addAttribute("currentSemester", currentSemester);

        // [STEP 3] Build danh sách View lớp học
        if (teacher != null) {
            List<ClassSubjectTeacher> assignments = classSubjectTeacherService.getAssignmentsForTeacher(teacher.getId(), selectedSemesterId);
            model.addAttribute("classViews", buildClassSubjectViews(assignments));
        } else {
            model.addAttribute("classViews", List.of());
        }
        model.addAttribute("activeMenu", "myclasses");
        return "teacher/classes/list";
    }

    /**
     * [WHAT] Hiển thị thông tin tổng quan của một lớp học.
     * 
     * @param id ID của lớp học.
     * @param model Model truyền dữ liệu.
     * @param teacher User đang đăng nhập.
     * @param session Session chứa thông tin.
     * @param redirectAttributes Báo lỗi nếu lớp đóng.
     * @return Redirect tới trang chi tiết môn học hoặc render giao diện chi tiết lớp.
     */
    @GetMapping("/{id}")
    public String classDetails(@PathVariable Long id, Model model, @AuthenticationPrincipal User teacher, HttpSession session,
                               RedirectAttributes redirectAttributes) {
        addDevRoleFlags(model, session);
        User currentTeacher = getCurrentUser(session);
        ClassRoom classRoom = classRoomService.getClassById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid class Id: " + id));

        // [STEP 1] Kiểm tra trạng thái lớp
        String inactiveRedirect = redirectIfInactiveTrainingClass(classRoom, redirectAttributes);
        if (inactiveRedirect != null) {
            return inactiveRedirect;
        }

        // [STEP 2] Xác thực quyền truy cập của giáo viên vào lớp
        if (currentTeacher == null || !classSubjectTeacherService.isTeacherAssignedToClass(id, currentTeacher.getId())) {
            throw new IllegalArgumentException("You do not have access to this class.");
        }

        // [STEP 3] Redirect tự động đến môn học mặc định nếu tìm thấy
        Subject defaultSubject = getDefaultSubjectForTeacher(classRoom, currentTeacher.getId());
        if (defaultSubject != null) {
            return "redirect:/teacher/classes/" + id + "/subjects/" + defaultSubject.getId();
        }
        return renderClassDetails(model, classRoom, null);
    }

    /**
     * [WHAT] Hiển thị chi tiết lớp học theo một môn học cụ thể.
     * 
     * @param classId ID lớp học.
     * @param subjectId ID môn học.
     * @param model Model truyền dữ liệu.
     * @param session Session hiện tại.
     * @param redirectAttributes Báo lỗi nếu lớp đóng.
     * @return Tên template hiển thị chi tiết lớp học.
     */
    @GetMapping("/{classId}/subjects/{subjectId}")
    public String classDetailsBySubject(@PathVariable Long classId,
                                        @PathVariable Long subjectId,
                                        Model model,
                                        HttpSession session,
                                        RedirectAttributes redirectAttributes) {
        addDevRoleFlags(model, session);
        User currentTeacher = getCurrentUser(session);
        ClassRoom classRoom = classRoomService.getClassById(classId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid class Id: " + classId));

        String inactiveRedirect = redirectIfInactiveTrainingClass(classRoom, redirectAttributes);
        if (inactiveRedirect != null) {
            return inactiveRedirect;
        }
        if (currentTeacher == null || !classSubjectTeacherService.isTeacherAssignedToClassSubject(classId, subjectId, currentTeacher.getId())) {
            throw new IllegalArgumentException("You do not have access to this class.");
        }

        Subject selectedSubject = getSubjectFromClass(classRoom, subjectId);
        return renderClassDetails(model, classRoom, selectedSubject);
    }

    /**
     * [WHAT] Hiển thị nội dung chi tiết của một bài học trong lớp học.
     * 
     * @param classId ID lớp học.
     * @param subjectId ID môn học.
     * @param lessonId ID bài học cụ thể.
     * @param model Model truyền dữ liệu.
     * @param session Session hiện tại.
     * @param redirectAttributes Báo lỗi nếu lớp đóng.
     * @return Tên template hiển thị bài học.
     */
    @GetMapping("/{classId}/subjects/{subjectId}/lessons/{lessonId}")
    public String lessonDetails(@PathVariable Long classId,
                                @PathVariable Long subjectId,
                                @PathVariable Long lessonId,
                                Model model,
                                HttpSession session,
                                RedirectAttributes redirectAttributes) {
        addDevRoleFlags(model, session);
        User currentTeacher = getCurrentUser(session);
        ClassRoom classRoom = classRoomService.getClassById(classId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid class Id: " + classId));
        String inactiveRedirect = redirectIfInactiveTrainingClass(classRoom, redirectAttributes);
        if (inactiveRedirect != null) {
            return inactiveRedirect;
        }
        if (currentTeacher == null || !classSubjectTeacherService.isTeacherAssignedToClassSubject(classId, subjectId, currentTeacher.getId())) {
            throw new IllegalArgumentException("You do not have access to this class.");
        }

        Subject selectedSubject = getSubjectFromClass(classRoom, subjectId);
        Lesson lesson = lessonService.getLessonById(lessonId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid lesson Id: " + lessonId));

        validateLessonBelongsToSubject(selectedSubject, lesson);

        // [STEP 1] Thu thập các tài nguyên và hoạt động trong bài học
        List<Material> materials = materialRepository.findAccessibleByLessonIdAndClassId(lessonId, classId);
        List<Assignment> assignments = assignmentRepository.findAccessibleByLessonIdAndClassIdOrderByDeadline(lessonId, classId);
        List<Quiz> quizzes = quizRepository.findAccessibleByLessonIdAndClassId(lessonId, classId);

        // [STEP 2] Xác định các mục bị khóa (đã có sinh viên tham gia)
        Set<Long> lockedQuizIds = quizzes.stream()
                .map(Quiz::getQuizId)
                .filter(Objects::nonNull)
                .filter(quizResultRepository::existsByQuiz_QuizId)
                .collect(Collectors.toSet());

        Set<Long> lockedAssignmentIds = assignments.stream()
                .map(Assignment::getAssignmentId)
                .filter(Objects::nonNull)
                .filter(id -> submissionRepository.countSubmissionsForAssignment(id) > 0)
                .collect(Collectors.toSet());

        model.addAttribute("classRoom", classRoom);
        model.addAttribute("selectedSubject", selectedSubject);
        model.addAttribute("lesson", lesson);
        model.addAttribute("materials", materials);
        model.addAttribute("assignments", assignments);
        model.addAttribute("lockedAssignmentIds", lockedAssignmentIds);
        model.addAttribute("quizzes", quizzes);
        model.addAttribute("overviewVideoUrl", lesson.getOverviewVideoUrl());
        model.addAttribute("lockedQuizIds", lockedQuizIds);

        // [STEP 3] Chuẩn bị danh sách bài học Sidebar
        List<Lesson> lessons = lessonService.getLessonsBySubjectId(selectedSubject.getId()).stream()
                .sorted(Comparator.comparing(Lesson::getLessonOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Lesson::getTitle, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
        for (Lesson ls : lessons) {
            ls.setMaterials(materialRepository.findAccessibleByLessonIdAndClassId(ls.getId(), classId));
        }
        model.addAttribute("lessons", lessons);
        model.addAttribute("currentLessonId", lessonId);

        model.addAttribute("offcanvasId", "tcLessonOffcanvas");
        model.addAttribute("offcanvasTitle", "Course Content");
        model.addAttribute("offcanvasLessons", lessons);
        model.addAttribute("offcanvasCurrentId", lessonId);
        model.addAttribute("offcanvasClassId", classRoom.getId());
        model.addAttribute("offcanvasSubjectId", selectedSubject.getId());
        model.addAttribute("offcanvasAudience", "teacher");
        model.addAttribute("activeMenu", "myclasses");
        
        return "teacher/classes/lesson-details";
    }

    /**
     * [WHAT] Điều hướng yêu cầu liệt kê bài học theo đường dẫn cũ sang view môn học.
     * 
     * @param classId ID của lớp học.
     * @return Lệnh redirect tới trang quản lý môn học của lớp.
     */
    @GetMapping("/{classId}/lessons")
    public String listLessons(@PathVariable Long classId) {
        return "redirect:/training/classes/" + classId + "/subjects";
    }

    /**
     * [WHAT] Thêm một tài liệu giảng dạy mới cho bài học trong lớp.
     * 
     * @param classId ID của lớp học.
     * @param lessonId ID của bài học.
     * @param subjectId (Tùy chọn) ID môn học hiện tại.
     * @param file File người dùng tải lên.
     * @param videoUrl Link video YouTube.
     * @param redirectAttributes Thông báo kết quả.
     * @return Redirect về lại trang chi tiết bài học.
     */
    @PostMapping("/{classId}/lessons/{lessonId}/materials/add")
    public String addClassMaterial(
            @PathVariable Long classId,
            @PathVariable Long lessonId,
            @RequestParam(name = "subjectId", required = false) Long subjectId,
            @RequestParam(name = "file", required = false) MultipartFile file,
            @RequestParam(name = "videoUrl", required = false) String videoUrl,
            RedirectAttributes redirectAttributes) {
        try {
            boolean hasFile = file != null && !file.isEmpty();
            boolean hasVideo = videoUrl != null && !videoUrl.isBlank();
            if (!hasFile && !hasVideo) {
                redirectAttributes.addFlashAttribute("errorMessage", "Please upload a file or provide a video URL.");
                return buildLessonRedirect(classId, lessonId, subjectId);
            }
            Lesson lesson = lessonService.getLessonById(lessonId).orElse(null);
            ClassRoom classRoom = classRoomService.getClassById(classId).orElse(null);
            if (lesson == null || classRoom == null) {
                redirectAttributes.addFlashAttribute("errorMessage", "Lesson or class not found.");
                return buildLessonRedirect(classId, lessonId, subjectId);
            }
            String inactiveRedirect = redirectIfInactiveTrainingClass(classRoom, redirectAttributes);
            if (inactiveRedirect != null) {
                return inactiveRedirect;
            }
            if (subjectId != null) {
                validateLessonBelongsToSubject(getSubjectFromClass(classRoom, subjectId), lesson);
            } else {
                validateLessonBelongsToClass(classRoom, lesson);
            }
            
            Material material = new Material();
            material.setLesson(lesson);
            material.setClassRoom(classRoom);
            if (hasFile) {
                Path uploadPath = Paths.get(uploadDir);
                if (!Files.exists(uploadPath)) {
                    Files.createDirectories(uploadPath);
                }
                MultipartFile uploadedFile = Objects.requireNonNull(file);
                String originalName = Objects.requireNonNull(uploadedFile.getOriginalFilename());
                String savedName = UUID.randomUUID() + "_" + originalName;
                Files.copy(uploadedFile.getInputStream(), uploadPath.resolve(savedName), StandardCopyOption.REPLACE_EXISTING);
                material.setFileName(originalName);
                material.setFileUrl("/uploads/" + savedName);
                material.setType("file");
            } else {
                lessonService.normalizeYouTubeUrlOrThrow(videoUrl);
                material.setVideoUrl(videoUrl.trim());
                material.setFileName("YouTube Video");
                material.setType("youtube");
            }
            materialRepository.save(material);
            redirectAttributes.addFlashAttribute("successMessage", "Material added successfully!");
        } catch (IOException | IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Failed to add material: " + e.getMessage());
        }
        return buildLessonRedirect(classId, lessonId, subjectId);
    }

    /**
     * [WHAT] Xóa một tài liệu gắn riêng với lớp học.
     * 
     * @param materialId ID tài liệu cần xóa.
     * @return Lệnh redirect về trang bài học.
     */
    @PostMapping("/{classId}/lessons/{lessonId}/materials/{materialId}/delete")
    public String deleteClassMaterial(
            @PathVariable Long classId,
            @PathVariable Long lessonId,
            @PathVariable Long materialId,
            @RequestParam(name = "subjectId", required = false) Long subjectId,
            RedirectAttributes redirectAttributes) {
        try {
            ClassRoom classRoom = classRoomService.getClassById(classId).orElse(null);
            String inactiveRedirect = classRoom != null ? redirectIfInactiveTrainingClass(classRoom, redirectAttributes) : null;
            if (inactiveRedirect != null) {
                return inactiveRedirect;
            }
            Material material = materialRepository.findById(Objects.requireNonNull(materialId)).orElse(null);
            if (material == null) {
                redirectAttributes.addFlashAttribute("errorMessage", "Material not found.");
                return buildLessonRedirect(classId, lessonId, subjectId);
            }
            if (material.getClassRoom() == null || !Objects.equals(material.getClassRoom().getId(), classId)) {
                redirectAttributes.addFlashAttribute("errorMessage", "Only class-specific materials can be deleted here.");
                return buildLessonRedirect(classId, lessonId, subjectId);
            }
            materialRepository.deleteById(materialId);
            redirectAttributes.addFlashAttribute("successMessage", "Material deleted successfully!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Failed to delete material: " + e.getMessage());
        }
        return buildLessonRedirect(classId, lessonId, subjectId);
    }

    /**
     * [WHAT] Tạo một bài tập (Assignment) mới cho bài học trong lớp.
     * 
     * @param title Tiêu đề bài tập.
     * @param deadline Hạn chót nộp bài.
     * @param maxScore Điểm tối đa.
     * @return Redirect về trang bài học.
     */
    @PostMapping("/{classId}/lessons/{lessonId}/assignments/add")
    public String addAssignment(
            @PathVariable Long classId,
            @PathVariable Long lessonId,
            @RequestParam(name = "subjectId", required = false) Long subjectId,
            @RequestParam String title,
            @RequestParam(name = "description", required = false) String description,
            @RequestParam(name = "deadline", required = false) LocalDateTime deadline,
            @RequestParam(name = "maxScore", required = false) Integer maxScore,
            RedirectAttributes redirectAttributes) {
        try {
            Lesson lesson = lessonService.getLessonById(lessonId)
                    .orElseThrow(() -> new IllegalArgumentException("Lesson not found."));
            ClassRoom classRoom = classRoomService.getClassById(classId)
                    .orElseThrow(() -> new IllegalArgumentException("Class not found."));
            String inactiveRedirect = redirectIfInactiveTrainingClass(classRoom, redirectAttributes);
            if (inactiveRedirect != null) {
                return inactiveRedirect;
            }
            validateLessonBelongsToClass(classRoom, lesson);

            if (title == null || title.isBlank()) {
                throw new IllegalArgumentException("Assignment title is required.");
            }
            validateAssignmentDeadline(deadline);
            validateMaxScore(maxScore);

            Assignment assignment = new Assignment();
            assignment.setLesson(lesson);
            assignment.setClassRoom(classRoom);
            assignment.setTitle(title.trim());
            assignment.setDescription(description);
            assignment.setDeadline(deadline);
            assignment.setMaxScore(maxScore);
            assignment.setQuizAss("ASSIGNMENT");
            assignment.setStatus(Boolean.TRUE);
            assignmentRepository.save(assignment);

            redirectAttributes.addFlashAttribute("successMessage", "Assignment added successfully!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Failed to add assignment: " + e.getMessage());
        }
        return buildLessonRedirect(classId, lessonId, subjectId);
    }

    /**
     * [WHAT] Xóa một bài tập hiện có và các bản nộp của sinh viên.
     * 
     * @param assignmentId ID bài tập cần xóa.
     * @return Redirect về trang bài học.
     */
    @PostMapping("/{classId}/lessons/{lessonId}/assignments/{assignmentId}/delete")
    public String deleteAssignment(
            @PathVariable Long classId,
            @PathVariable Long lessonId,
            @PathVariable Long assignmentId,
            @RequestParam(name = "subjectId", required = false) Long subjectId,
            RedirectAttributes redirectAttributes) {
        try {
            ClassRoom classRoom = classRoomService.getClassById(classId)
                    .orElseThrow(() -> new IllegalArgumentException("Class not found."));
            String inactiveRedirect = redirectIfInactiveTrainingClass(classRoom, redirectAttributes);
            if (inactiveRedirect != null) {
                return inactiveRedirect;
            }

            Assignment assignment = assignmentRepository.findById(Objects.requireNonNull(assignmentId))
                    .orElseThrow(() -> new IllegalArgumentException("Assignment not found."));
            validateAssignmentMatchesLessonAndClassScope(classId, lessonId, assignment);

            // [STEP 1] Xóa các bản nộp liên quan trước
            submissionRepository.deleteAll(submissionRepository.findByAssignment_AssignmentId(assignmentId));
            
            // [STEP 2] Thực hiện xóa bài tập
            assignmentRepository.delete(assignment);
            redirectAttributes.addFlashAttribute("successMessage", "Assignment deleted successfully!");
        } catch (DataIntegrityViolationException e) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Cannot delete this assignment because related records still exist.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Failed to delete assignment: " + e.getMessage());
        }
        return buildLessonRedirect(classId, lessonId, subjectId);
    }

    /**
     * [WHAT] Cập nhật thông tin của một bài tập hiện có.
     * 
     * @param assignmentId ID bài tập.
     * @param title Tiêu đề mới.
     * @return Redirect về trang bài học.
     */
    @PostMapping("/{classId}/lessons/{lessonId}/assignments/{assignmentId}/edit")
    public String editAssignment(
            @PathVariable Long classId,
            @PathVariable Long lessonId,
            @PathVariable Long assignmentId,
            @RequestParam(name = "subjectId", required = false) Long subjectId,
            @RequestParam String title,
            @RequestParam(name = "description", required = false) String description,
            @RequestParam(name = "deadline", required = false) java.time.LocalDateTime deadline,
            @RequestParam(name = "maxScore", required = false) Integer maxScore,
            RedirectAttributes redirectAttributes) {
        try {
            ClassRoom classRoom = classRoomService.getClassById(classId)
                    .orElseThrow(() -> new IllegalArgumentException("Class not found."));
            String inactiveRedirect = redirectIfInactiveTrainingClass(classRoom, redirectAttributes);
            if (inactiveRedirect != null) {
                return inactiveRedirect;
            }
            Assignment assignment = assignmentRepository.findById(assignmentId)
                    .orElseThrow(() -> new IllegalArgumentException("Assignment not found."));
            
            validateAssignmentMatchesLessonAndClassScope(classId, lessonId, assignment);

            if (title == null || title.isBlank()) {
                throw new IllegalArgumentException("Assignment title is required.");
            }
            validateMaxScore(maxScore);

            assignment.setTitle(title.trim());
            assignment.setDescription(description);
            assignment.setDeadline(deadline);
            assignment.setMaxScore(maxScore);
            assignmentRepository.save(assignment);

            redirectAttributes.addFlashAttribute("successMessage", "Assignment updated successfully!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Failed to update assignment: " + e.getMessage());
        }
        return buildLessonRedirect(classId, lessonId, subjectId);
    }

    /**
     * [WHAT] Xác thực bài tập có thuộc đúng phạm vi bài học và lớp học đang xét hay không.
     * 
     * @param classId ID lớp học.
     * @param lessonId ID bài học.
     * @param assignment Thực thể bài tập.
     * @throws IllegalArgumentException Nếu sai ngữ cảnh.
     */
    private static void validateAssignmentMatchesLessonAndClassScope(Long classId, Long lessonId, Assignment assignment) {
        if (assignment.getLesson() == null || !Objects.equals(assignment.getLesson().getId(), lessonId)) {
            throw new IllegalArgumentException("Assignment does not belong to this lesson.");
        }
        if (assignment.getClassRoom() == null || !Objects.equals(assignment.getClassRoom().getId(), classId)) {
            throw new IllegalArgumentException("Assignment does not belong to this class.");
        }
    }

    /**
     * [WHAT] Kiểm tra hạn chót bài tập phải ở tương lai.
     */
    private static void validateAssignmentDeadline(LocalDateTime deadline) {
        if (deadline != null && deadline.isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("Assignment deadline cannot be in the past.");
        }
    }

    /**
     * [WHAT] Kiểm tra điểm tối đa bài tập.
     */
    private static void validateMaxScore(Integer maxScore) {
        if (maxScore != null && maxScore < 0) {
            throw new IllegalArgumentException("Max score cannot be negative.");
        }
    }

    /**
     * [WHAT] Xác thực bài học có nằm trong môn học của lớp hay không.
     */
    private void validateLessonBelongsToClass(ClassRoom classRoom, Lesson lesson) {
        boolean belongsToClass = classRoom.getSubjects() != null
                && classRoom.getSubjects().stream()
                .anyMatch(subject -> subject != null
                        && subject.getId() != null
                        && lesson.getSubject() != null
                        && subject.getId().equals(lesson.getSubject().getId()));
        if (!belongsToClass) {
            throw new IllegalArgumentException("This lesson does not belong to the selected class.");
        }
    }

    /**
     * [WHAT] Xác thực bài học thuộc về môn học được chỉ định.
     */
    private void validateLessonBelongsToSubject(Subject subject, Lesson lesson) {
        boolean belongsToSubject = subject != null
                && subject.getId() != null
                && lesson.getSubject() != null
                && Objects.equals(subject.getId(), lesson.getSubject().getId());
        if (!belongsToSubject) {
            throw new IllegalArgumentException("This lesson does not belong to the selected subject.");
        }
    }

    /**
     * [WHAT] Chuẩn bị dữ liệu và render giao diện chi tiết lớp học.
     * 
     * @param model Model truyền dữ liệu.
     * @param classRoom Thực thể lớp.
     * @param selectedSubject Môn học chọn lọc.
     * @return Tên template hiển thị.
     */
    private String renderClassDetails(Model model, ClassRoom classRoom, Subject selectedSubject) {
        model.addAttribute("classRoom", classRoom);
        model.addAttribute("selectedSubject", selectedSubject);
        model.addAttribute("activeMenu", "myclasses");
        model.addAttribute("classSubjectTeachers", classSubjectTeacherService.getAssignmentsForClass(classRoom.getId()));

        List<Lesson> lessons = selectedSubject != null
                ? lessonService.getLessonsBySubjectId(selectedSubject.getId()).stream()
                .sorted(Comparator.comparing(Lesson::getLessonOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Lesson::getTitle, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList()
                : List.of();
        for (Lesson lesson : lessons) {
            lesson.setMaterials(materialRepository.findAccessibleByLessonIdAndClassId(lesson.getId(), classRoom.getId()));
        }
        model.addAttribute("lessons", lessons);
        model.addAttribute("quizzes", quizRepository.findByClassRoom_Id(classRoom.getId()).stream()
                .filter(quiz -> selectedSubject == null
                        || quiz.getLesson() == null
                        || (quiz.getLesson().getSubject() != null
                        && Objects.equals(quiz.getLesson().getSubject().getId(), selectedSubject.getId())))
                .toList());

        return "teacher/classes/details";
    }

    /**
     * [WHAT] Chuyển đổi dữ liệu phân công giảng dạy sang View Model danh sách lớp cho giáo viên.
     * 
     * [WHY] Tính toán động các chỉ số sĩ số và bài tập cần chấm.
     * 
     * @param assignments Danh sách phân công.
     * @return Danh sách ClassSubjectView.
     */
    private List<ClassSubjectView> buildClassSubjectViews(List<ClassSubjectTeacher> assignments) {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        return assignments.stream()
                .filter(a -> a != null && a.getClassRoom() != null && a.getSubject() != null)
                .map(a -> {
                    int lessonCount = lessonService.getLessonsBySubjectId(a.getSubject().getId()).size();
                    int studentCount = a.getClassRoom().getStudents() != null ? a.getClassRoom().getStudents().size() : 0;
                    String semesterValue = a.getClassRoom().getSemester() != null ? a.getClassRoom().getSemester().getValue() : null;

                    var assignmentList = assignmentRepository.findByLesson_Subject_IdAndClassRoom_Id(a.getSubject().getId(), a.getClassRoom().getId());
                    int pendingGradingCount = 0;
                    java.time.LocalDateTime nearestDeadline = null;
                    if (assignmentList != null) {
                        for (Assignment assignment : assignmentList) {
                            var subs = submissionRepository.findByAssignment_AssignmentId(assignment.getAssignmentId());
                            if (subs != null) {
                                for (var sub : subs) if (sub != null && sub.getGrade() == null) pendingGradingCount++;
                            }
                            if (assignment.getDeadline() != null && assignment.getDeadline().isAfter(now)) {
                                if (nearestDeadline == null || assignment.getDeadline().isBefore(nearestDeadline)) nearestDeadline = assignment.getDeadline();
                            }
                        }
                    }

                    String deadlineLabel = null;
                    String deadlineCss = null;
                    if (nearestDeadline != null) {
                        long days = java.time.Duration.between(now, nearestDeadline).toDays();
                        if (days < 0) { deadlineCss = "overdue"; deadlineLabel = "Overdue"; }
                        else if (days <= 3) {
                            deadlineCss = "due-soon";
                            deadlineLabel = days == 0 ? "Due today" : days == 1 ? "Due tomorrow" : "Due in " + days + " days";
                        } else { deadlineCss = "due-later"; deadlineLabel = "Due " + nearestDeadline.toLocalDate(); }
                    }

                    return new ClassSubjectView(a.getClassRoom().getId(), a.getClassRoom().getCode(), a.getSubject().getId(), a.getSubject().getName(),
                            a.getTeacher() != null ? a.getTeacher().getFullName() : null, semesterValue, lessonCount, studentCount, pendingGradingCount, deadlineLabel, deadlineCss);
                })
                .sorted(Comparator.comparing(ClassSubjectView::displayLabel, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /**
     * [WHAT] Tìm môn học đầu tiên giáo viên dạy trong lớp.
     */
    private Subject getDefaultSubjectForTeacher(ClassRoom classRoom, Long teacherId) {
        if (classRoom == null || teacherId == null) return null;
        List<ClassSubjectTeacher> assignments = classSubjectTeacherService.getAssignmentsForTeacher(teacherId, null).stream()
                .filter(a -> a.getClassRoom() != null && Objects.equals(a.getClassRoom().getId(), classRoom.getId()))
                .toList();
        return assignments.stream()
                .map(ClassSubjectTeacher::getSubject)
                .filter(s -> s != null && s.getId() != null)
                .min(Comparator.comparing(Subject::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .orElse(null);
    }

    /**
     * [WHAT] Lấy môn học cụ thể từ danh sách lớp.
     */
    private Subject getSubjectFromClass(ClassRoom classRoom, Long subjectId) {
        if (classRoom.getSubjects() == null) throw new IllegalArgumentException("This class has no subjects assigned.");
        return classRoom.getSubjects().stream()
                .filter(subject -> subject != null && Objects.equals(subject.getId(), subjectId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("This subject does not belong to the selected class."));
    }

    /**
     * [WHAT] Tạo URL redirect cho bài học.
     */
    private String buildLessonRedirect(Long classId, Long lessonId, Long subjectId) {
        String redirect = "redirect:/teacher/classes/" + classId;
        if (subjectId != null) redirect += "/subjects/" + subjectId;
        return redirect + "/lessons/" + lessonId;
    }
}
