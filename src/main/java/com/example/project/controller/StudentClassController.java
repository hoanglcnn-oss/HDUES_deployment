package com.example.project.controller;

import com.example.project.entity.ClassRoom;
import com.example.project.entity.Lesson;
import com.example.project.entity.Material;
import com.example.project.entity.Assignment;
import com.example.project.entity.Quiz;
import com.example.project.entity.Submission;
import com.example.project.entity.Setting;
import com.example.project.entity.Subject;
import com.example.project.entity.User;
import com.example.project.repository.AssignmentRepository;
import com.example.project.repository.MaterialRepository;
import com.example.project.repository.QuizRepository;
import com.example.project.repository.QuizResultRepository;
import com.example.project.repository.SubmissionRepository;
import com.example.project.repository.UserRepository;
import com.example.project.service.ClassRoomService;
import com.example.project.service.ClassSubjectTeacherService;
import com.example.project.service.LessonService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * [WHAT] Controller quản lý các lớp học và lộ trình học tập dành cho Sinh viên.
 * 
 * [WHY] Cung cấp giao diện cho sinh viên xem danh sách các lớp đang học, tài liệu giảng dạy, 
 * thực hiện nộp bài tập (Assignment) và tham gia các bài kiểm tra trắc nghiệm (Quiz).
 * 
 * [ANNOTATIONS]
 * - @Controller: Đánh dấu class xử lý các yêu cầu web và trả về View.
 * - @RequestMapping("/student/classes"): Tiền tố URL cho tất cả các tính năng của sinh viên.
 * - @RequiredArgsConstructor: Tự động inject các Repository và Service thông qua constructor.
 */
@Controller
@RequestMapping("/student/classes")
@RequiredArgsConstructor
public class StudentClassController {

    /**
     * [WHAT] Record chứa dữ liệu hiển thị cho một môn học trong danh sách lớp của sinh viên.
     * [WHY] Tổng hợp các thông tin về tiến độ học tập, bài tập sắp tới và trạng thái nộp bài để sinh viên dễ dàng theo dõi.
     */
    private record ClassSubjectView(
            Long classId,
            String classCode,
            Long subjectId,
            String subjectName,
            String teacherName,
            String semesterValue,
            int lessonCount,
            String upcomingAssignmentTitle,
            java.time.LocalDateTime upcomingDeadline,
            String submissionStatus
    ) {
        /**
         * [WHAT] Tạo nhãn hiển thị mã lớp và tên môn.
         * @return Chuỗi định dạng "MãLớp - TênMôn".
         */
        private String displayLabel() {
            return subjectName != null && !subjectName.isBlank()
                    ? classCode + " - " + subjectName
                    : classCode;
        }

        /**
         * [WHAT] Phân loại nhãn hạn chót dựa trên thời gian hiện tại.
         * @return "Overdue" (Quá hạn), "Due soon" (Sắp tới hạn), hoặc "Upcoming".
         */
        private String deadlineLabel() {
            if (upcomingDeadline == null) return null;
            java.time.LocalDateTime now = java.time.LocalDateTime.now();
            if (upcomingDeadline.isBefore(now)) return "Overdue";
            if (upcomingDeadline.isBefore(now.plusDays(3))) return "Due soon";
            return "Upcoming";
        }

        /**
         * [WHAT] Trả về class CSS tương ứng với trạng thái nộp bài.
         * [WHY] Giúp giao diện hiển thị màu sắc trực quan (xanh/đỏ/vàng) cho sinh viên nhận biết tình trạng bài làm.
         * @return Tên class CSS (badge-...).
         */
        public String submissionCssClass() {
            if (submissionStatus == null) {
                return "badge-pending";
            }
            return switch (submissionStatus) {
                case "SUBMITTED" -> "badge-submitted";
                case "RESUBMIT_ALLOWED" -> "badge-resubmit";
                case "OVERDUE" -> "badge-overdue";
                case "DUE_SOON" -> "badge-due-soon";
                default -> "badge-pending";
            };
        }
    }

    private final ClassRoomService classRoomService;
    private final ClassSubjectTeacherService classSubjectTeacherService;
    private final LessonService lessonService;
    private final MaterialRepository materialRepository;
    private final AssignmentRepository assignmentRepository;
    private final QuizRepository quizRepository;
    private final QuizResultRepository quizResultRepository;
    private final SubmissionRepository submissionRepository;
    private final UserRepository userRepository;
    @Value("${app.upload.dir:uploads}")
    private String uploadDir;

    /**
     * [WHAT] Phân giải ID học kỳ được chọn từ tham số yêu cầu (Request Parameter).
     * 
     * [WHY] Đảm bảo luôn có một ngữ cảnh học kỳ hợp lệ để lọc dữ liệu lớp học, 
     * ưu tiên lựa chọn của sinh viên hoặc mặc định lấy học kỳ mới nhất của hệ thống.
     * 
     * @param rawSemesterId Chuỗi ID nhận từ giao diện.
     * @param latestSemester Thực thể học kỳ mới nhất (dùng làm fallback).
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
     * [WHAT] Lấy thông tin thực thể User (Sinh viên) hiện tại đang đăng nhập.
     * 
     * [WHY] Hỗ trợ đa dạng phương thức định danh: Spring Security (Local/OAuth2) 
     * và cơ chế giả lập đăng nhập (DevLogin) phục vụ kiểm thử nhanh.
     * 
     * @return Thực thể User tương ứng hoặc null nếu không tìm thấy thông tin xác thực.
     */
    private User getCurrentUser() {
        // [STEP 1] Kiểm tra xác thực chính quy qua Spring Security Context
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

        // [STEP 2] Fallback: Kiểm tra thông tin DevLogin được lưu trong HTTP Session
        try {
            var request = ((org.springframework.web.context.request.ServletRequestAttributes)
                    org.springframework.web.context.request.RequestContextHolder.currentRequestAttributes())
                    .getRequest();
            Object devUserId = request.getSession(false) != null
                    ? request.getSession(false).getAttribute("dev_user_id") : null;
            if (devUserId instanceof Long id) {
                return userRepository.findById(id).orElse(null);
            }
        } catch (IllegalStateException ignored) {
            // Bỏ qua nếu không trong ngữ cảnh request (ví dụ: chạy task ngầm)
        }
        return null;
    }

    /**
     * [WHAT] Hiển thị danh sách các lớp học mà sinh viên hiện tại đã đăng ký tham gia.
     * 
     * [WHY] Cho phép sinh viên theo dõi tiến độ học tập đa môn, kiểm tra nhanh các bài tập 
     * sắp tới hạn và lọc dữ liệu theo từng học kỳ cụ thể.
     * 
     * [ANNOTATIONS]
     * - @GetMapping: Ánh xạ yêu cầu GET.
     * 
     * @param semesterId (Tùy chọn) ID học kỳ để lọc danh sách.
     * @param search (Tùy chọn) Từ khóa tìm kiếm tên môn/mã lớp.
     * @param model Model truyền dữ liệu xuống giao diện.
     * @return Tên template "student/classes/list".
     */
    @GetMapping
    public String listClasses(
            @RequestParam(name = "semesterId", required = false) String semesterId,
            @RequestParam(name = "search", required = false) String search,
            Model model) {
        User student = getCurrentUser();
        
        // [STEP 1] Xác định danh sách học kỳ và phân giải học kỳ đang được chọn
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
        model.addAttribute("searchQuery", search != null ? search : "");

        // [STEP 2] Truy vấn danh sách lớp và chuyển đổi sang View Model hiển thị
        if (student != null) {
            List<ClassRoom> classes = selectedSemesterId != null
                    ? classRoomService.getClassesByStudentIdAndSemester(student.getId(), selectedSemesterId)
                    : classRoomService.getClassesByStudentId(student.getId());
            
            List<ClassSubjectView> views = buildClassSubjectViews(classes, student);
            model.addAttribute("classViews", views);
        } else {
            model.addAttribute("classViews", List.of());
        }
        model.addAttribute("activeMenu", "myclasses");
        return "student/classes/list";
    }

    /**
     * [WHAT] Hiển thị thông tin tổng quan của một lớp học dành cho sinh viên.
     * 
     * [WHY] Đóng vai trò là trang chủ của lớp. Nếu lớp chỉ có duy nhất một môn học, 
     * hệ thống sẽ tự động redirect thẳng vào môn đó để tối ưu trải nghiệm người dùng.
     * 
     * @param id ID của lớp học.
     * @param model Model truyền dữ liệu.
     * @return Lệnh redirect hoặc render chi tiết lớp.
     */
    @GetMapping("/{id}")
    public String classDetails(@PathVariable Long id, Model model) {
        User currentStudent = getCurrentUser();
        // Kiểm tra quyền truy cập: sinh viên phải thuộc danh sách lớp này
        if (currentStudent == null || !classRoomService.isStudentAssignedToClass(id, currentStudent.getId())) {
            throw new IllegalArgumentException("You do not have access to this class.");
        }

        ClassRoom classRoom = classRoomService.getClassById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid class Id: " + id));
        
        // Tự động điều hướng đến môn học mặc định (đầu tiên) nếu tìm thấy
        Subject defaultSubject = getDefaultSubject(classRoom);
        if (defaultSubject != null) {
            return "redirect:/student/classes/" + id + "/subjects/" + defaultSubject.getId();
        }
        return renderClassDetails(model, currentStudent, classRoom, null);
    }

    /**
     * [WHAT] Hiển thị chi tiết lớp học theo một môn học cụ thể sinh viên đang theo học.
     * 
     * @param classId ID lớp học.
     * @param subjectId ID môn học trong lớp.
     * @return Tên template hiển thị chi tiết môn học của lớp.
     */
    @GetMapping("/{classId}/subjects/{subjectId}")
    public String classDetailsBySubject(@PathVariable Long classId,
                                        @PathVariable Long subjectId,
                                        Model model) {
        User currentStudent = getCurrentUser();
        if (currentStudent == null || !classRoomService.isStudentAssignedToClass(classId, currentStudent.getId())) {
            throw new IllegalArgumentException("You do not have access to this class.");
        }

        ClassRoom classRoom = classRoomService.getClassById(classId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid class Id: " + classId));
        
        Subject selectedSubject = getSubjectFromClass(classRoom, subjectId);
        return renderClassDetails(model, currentStudent, classRoom, selectedSubject);
    }

    /**
     * [WHAT] Hiển thị nội dung chi tiết của một bài học bao gồm tài liệu, bài tập và bài trắc nghiệm.
     * 
     * [WHY] Giúp sinh viên nắm bắt lộ trình bài học. Hệ thống tự động tính toán các chỉ số nộp bài 
     * (có được nộp không, bài nào sắp hết hạn) để hiển thị thông báo nhắc nhở phù hợp.
     * 
     * @param classId ID lớp học.
     * @param subjectId ID môn học.
     * @param lessonId ID bài học cụ thể.
     * @param model Model truyền dữ liệu.
     * @return Tên template "student/classes/lesson-details".
     */
    @GetMapping("/{classId}/subjects/{subjectId}/lessons/{lessonId}")
    public String lessonDetails(@PathVariable Long classId,
                                @PathVariable Long subjectId,
                                @PathVariable Long lessonId,
                                Model model) {
        // [STEP 1] Xác thực quyền truy cập và tính nhất quán của dữ liệu
        User currentStudent = getCurrentUser();
        if (currentStudent == null || !classRoomService.isStudentAssignedToClass(classId, currentStudent.getId())) {
            throw new IllegalArgumentException("You do not have access to this class.");
        }

        ClassRoom classRoom = classRoomService.getClassById(classId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid class Id: " + classId));
        Subject selectedSubject = getSubjectFromClass(classRoom, subjectId);
        Lesson lesson = lessonService.getLessonById(lessonId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid lesson Id: " + lessonId));

        if (lesson.getSubject() == null || !Objects.equals(lesson.getSubject().getId(), selectedSubject.getId())) {
            throw new IllegalArgumentException("This lesson does not belong to the selected subject.");
        }

        // [STEP 2] Truy vấn tài nguyên bài học và trạng thái tương tác của sinh viên
        List<Material> materials = materialRepository.findAccessibleByLessonIdAndClassId(lessonId, classId);
        List<Assignment> assignments = assignmentRepository.findAccessibleByLessonIdAndClassIdOrderByDeadline(lessonId, classId);
        List<Quiz> quizzes = quizRepository.findAccessibleByLessonIdAndClassId(lessonId, classId);
        
        // Lấy danh sách các bài Quiz sinh viên đã thực hiện
        Set<Long> doneQuizIds = quizResultRepository.findByUser_Id(currentStudent.getId()).stream()
                .map(result -> result.getQuiz() != null ? result.getQuiz().getQuizId() : null)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        
        // Lấy danh sách các bài tập sinh viên đã nộp trong lớp này
        List<Submission> submissions = assignments.stream()
                .map(assignment -> submissionRepository.findByAssignment_AssignmentIdAndUser_IdAndClassRoom_Id(
                        assignment.getAssignmentId(), currentStudent.getId(), classId))
                .flatMap(Optional::stream)
                .toList();

        model.addAttribute("classRoom", classRoom);
        model.addAttribute("selectedSubject", selectedSubject);
        model.addAttribute("lesson", lesson);
        model.addAttribute("materials", materials);
        model.addAttribute("assignments", assignments);
        model.addAttribute("quizzes", quizzes);
        model.addAttribute("overviewVideoUrl", lesson.getOverviewVideoUrl());
        model.addAttribute("doneQuizIds", doneQuizIds);

        // [STEP 3] Chuẩn bị danh sách bài học cho Sidebar (có sắp xếp)
        List<Lesson> lessons = lessonService.getLessonsBySubjectId(selectedSubject.getId()).stream()
                .sorted(Comparator.comparing(Lesson::getLessonOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Lesson::getTitle, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
        for (Lesson ls : lessons) {
            ls.setMaterials(materialRepository.findAccessibleByLessonIdAndClassId(ls.getId(), classId));
        }
        model.addAttribute("lessons", lessons);
        model.addAttribute("currentLessonId", lessonId);

        // [STEP 4] Tính toán logic nộp bài phức tạp cho từng bài tập
        Map<Long, Submission> submissionByAssignmentId = submissions.stream()
                .filter(s -> s.getAssignment() != null && s.getAssignment().getAssignmentId() != null)
                .collect(Collectors.toMap(s -> s.getAssignment().getAssignmentId(), s -> s, (a, b) -> a));
        
        Map<Long, Boolean> canSubmitByAssignmentId = new LinkedHashMap<>();
        Map<Long, Boolean> dueSoonByAssignmentId = new LinkedHashMap<>();
        Map<Long, String> submitNoticeByAssignmentId = new LinkedHashMap<>();
        Map<Long, String> submitCardButtonLabelByAssignmentId = new LinkedHashMap<>();
        LocalDateTime now = LocalDateTime.now();

        for (Assignment assignment : assignments) {
            Submission submission = submissionByAssignmentId.get(assignment.getAssignmentId());
            boolean resubmissionAllowed = submission != null && "RESUBMIT_ALLOWED".equalsIgnoreCase(submission.getStatus());
            boolean deadlinePassed = assignment.getDeadline() != null && now.isAfter(assignment.getDeadline());
            
            // Quyền nộp bài: Chưa nộp & còn hạn HOẶC Đã nộp & được giáo viên cho phép nộp lại
            boolean canSubmit = submission == null ? !deadlinePassed : resubmissionAllowed;
            canSubmitByAssignmentId.put(assignment.getAssignmentId(), canSubmit);
            
            // Cảnh báo sắp hết hạn (trong vòng 3 ngày tới)
            boolean dueSoon = assignment.getDeadline() != null && canSubmit && submission == null
                    && assignment.getDeadline().isBefore(now.plusDays(3));
            dueSoonByAssignmentId.put(assignment.getAssignmentId(), dueSoon);

            submitCardButtonLabelByAssignmentId.put(assignment.getAssignmentId(), resubmissionAllowed ? "Submit new version" : "Submit work");

            // Xây dựng thông báo trạng thái nộp bài
            if (submission != null && resubmissionAllowed) {
                submitNoticeByAssignmentId.put(assignment.getAssignmentId(), "Your teacher has allowed you to submit a new version for this assignment.");
            } else if (submission != null) {
                submitNoticeByAssignmentId.put(assignment.getAssignmentId(), "You have already submitted this assignment. Further submissions are locked.");
            } else if (deadlinePassed) {
                submitNoticeByAssignmentId.put(assignment.getAssignmentId(), "This assignment is past its deadline, submissions are closed.");
            }
        }
        
        model.addAttribute("submissionByAssignmentId", submissionByAssignmentId);
        model.addAttribute("canSubmitByAssignmentId", canSubmitByAssignmentId);
        model.addAttribute("dueSoonByAssignmentId", dueSoonByAssignmentId);
        model.addAttribute("submitNoticeByAssignmentId", submitNoticeByAssignmentId);
        model.addAttribute("submitCardButtonLabelByAssignmentId", submitCardButtonLabelByAssignmentId);
        
        // Thiết lập cấu hình cho Menu Offcanvas
        model.addAttribute("offcanvasId", "ldLessonOffcanvas");
        model.addAttribute("offcanvasTitle", "Course Content");
        model.addAttribute("offcanvasLessons", lessons);
        model.addAttribute("offcanvasCurrentId", lessonId);
        model.addAttribute("offcanvasClassId", classRoom.getId());
        model.addAttribute("offcanvasSubjectId", selectedSubject.getId());
        model.addAttribute("offcanvasAudience", "student");
        model.addAttribute("activeMenu", "myclasses");
        
        return "student/classes/lesson-details";
    }

    /**
     * [WHAT] Xử lý yêu cầu nộp tệp tin bài tập của sinh viên.
     * 
     * [WHY] Thực hiện các kiểm tra nghiệp vụ về định dạng file (.doc, .docx), trạng thái hạn chót 
     * và quyền nộp lại trước khi lưu trữ file vật lý và cập nhật cơ sở dữ liệu.
     * 
     * @param classId ID lớp học.
     * @param lessonId ID bài học.
     * @param assignmentId ID bài tập.
     * @param file Đối tượng tệp tin được tải lên.
     * @return Redirect về lại trang bài học.
     */
    @PostMapping("/{classId}/lessons/{lessonId}/assignments/{assignmentId}/submit")
    public String submitAssignment(@PathVariable Long classId,
                                   @PathVariable Long lessonId,
                                   @PathVariable Long assignmentId,
                                   @RequestParam(name = "subjectId", required = false) Long subjectId,
                                   @RequestParam("file") MultipartFile file,
                                   RedirectAttributes redirectAttributes) {
        User currentStudent = getCurrentUser();
        if (currentStudent == null || !classRoomService.isStudentAssignedToClass(classId, currentStudent.getId())) {
            throw new IllegalArgumentException("You do not have access to this class.");
        }

        try {
            // [STEP 1] Kiểm tra định dạng tệp và sự tồn tại của dữ liệu
            if (file == null || file.isEmpty()) {
                throw new IllegalArgumentException("Please choose a file to submit.");
            }
            String originalName = Objects.requireNonNull(file.getOriginalFilename());
            String normalizedName = originalName.trim().toLowerCase();
            if (!(normalizedName.endsWith(".doc") || normalizedName.endsWith(".docx"))) {
                throw new IllegalArgumentException("Only .doc or .docx files are supported.");
            }

            ClassRoom classRoom = classRoomService.getClassById(classId)
                    .orElseThrow(() -> new IllegalArgumentException("Class not found."));
            Assignment assignment = assignmentRepository.findById(Objects.requireNonNull(assignmentId))
                    .orElseThrow(() -> new IllegalArgumentException("Assignment not found."));

            // [STEP 2] Xử lý lưu trữ tệp tin vật lý
            Path uploadPath = Paths.get(uploadDir);
            if (!Files.exists(uploadPath)) {
                Files.createDirectories(uploadPath);
            }
            String savedName = UUID.randomUUID() + "_" + originalName;
            Files.copy(file.getInputStream(), uploadPath.resolve(savedName), StandardCopyOption.REPLACE_EXISTING);

            // [STEP 3] Cập nhật (Upsert) trạng thái nộp bài trong Database
            Submission submission = submissionRepository
                    .findByAssignment_AssignmentIdAndUser_IdAndClassRoom_Id(assignmentId, currentStudent.getId(), classId)
                    .orElseGet(Submission::new);
            
            boolean resubmissionAllowed = "RESUBMIT_ALLOWED".equalsIgnoreCase(submission.getStatus());
            boolean deadlinePassed = assignment.getDeadline() != null && LocalDateTime.now().isAfter(assignment.getDeadline());
            
            if (deadlinePassed && !resubmissionAllowed) {
                throw new IllegalArgumentException("Deadline has passed. Resubmission is not allowed.");
            }
            if (submission.getSubmissionId() != null && !resubmissionAllowed) {
                throw new IllegalArgumentException("You have already submitted. Wait for resubmission permission.");
            }

            submission.setAssignment(assignment);
            submission.setClassRoom(classRoom);
            submission.setUser(currentStudent);
            submission.setSubmittedAt(LocalDateTime.now());
            submission.setFileName(originalName);
            submission.setFilePath("/uploads/" + savedName);
            submission.setStatus("SUBMITTED");
            submissionRepository.save(submission);

            redirectAttributes.addFlashAttribute("successMessage", "Assignment submitted successfully.");
        } catch (IOException | IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }

        // Tự động tìm Subject ID nếu thiếu để redirect về đúng ngữ cảnh
        Long sid = subjectId;
        if (sid == null) {
            sid = lessonService.getLessonById(lessonId).map(Lesson::getSubject).map(Subject::getId).orElse(null);
        }
        return sid != null 
            ? "redirect:/student/classes/" + classId + "/subjects/" + sid + "/lessons/" + lessonId
            : "redirect:/student/classes/" + classId;
    }

    // Legacy route — redirect về training side.
    @GetMapping("/{classId}/lessons")
    public String listLessons(@PathVariable Long classId) {
        return "redirect:/training/classes/" + classId + "/subjects";
    }

    /**
     * [WHAT] Chuẩn bị dữ liệu và render giao diện chi tiết lớp học dành cho sinh viên.
     * 
     * [WHY] Trung tâm xử lý hiển thị chung cho trang chi tiết lớp, tự động tải danh sách bài học, 
     * tài liệu tương ứng và kiểm tra trạng thái hoàn thành các bài trắc nghiệm.
     * 
     * @param model Model truyền dữ liệu.
     * @param currentStudent Thực thể sinh viên đang đăng nhập.
     * @param classRoom Thực thể lớp học.
     * @param selectedSubject Môn học đang được chọn lọc (nếu có).
     * @return Tên template hiển thị "student/classes/details".
     */
    private String renderClassDetails(Model model, User currentStudent, ClassRoom classRoom, Subject selectedSubject) {
        model.addAttribute("classRoom", classRoom);
        model.addAttribute("selectedSubject", selectedSubject);
        model.addAttribute("activeMenu", "myclasses");
        
        // [STEP 1] Tải thông tin giáo viên phụ trách môn học trong lớp
        var classSubjectTeachers = classSubjectTeacherService.getAssignmentsForClass(classRoom.getId());
        model.addAttribute("classSubjectTeachers", classSubjectTeachers);
        model.addAttribute("selectedSubjectTeacher", resolveTeacherForSubject(classSubjectTeachers, selectedSubject));

        // [STEP 2] Tải và sắp xếp danh sách bài học cùng tài liệu kèm theo
        List<Lesson> lessons = selectedSubject != null
                ? lessonService.getLessonsBySubjectId(selectedSubject.getId()).stream()
                .sorted(Comparator.comparing(Lesson::getLessonOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Lesson::getTitle, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList()
                : List.of();
        for (Lesson lesson : lessons) {
            List<Material> materials = materialRepository.findAccessibleByLessonIdAndClassId(lesson.getId(), classRoom.getId());
            lesson.setMaterials(materials);
        }
        model.addAttribute("lessons", lessons);

        // [STEP 3] Lọc danh sách bài trắc nghiệm (Quiz) và đánh dấu trạng thái hoàn thành
        List<Quiz> quizzes = quizRepository.findByClassRoom_Id(classRoom.getId()).stream()
                .filter(quiz -> selectedSubject == null
                        || quiz.getLesson() == null
                        || (quiz.getLesson().getSubject() != null
                        && Objects.equals(quiz.getLesson().getSubject().getId(), selectedSubject.getId())))
                .toList();
        
        Set<Long> doneQuizIds = currentStudent != null
                ? quizResultRepository.findByUser_Id(currentStudent.getId()).stream()
                .map(result -> result.getQuiz().getQuizId())
                .collect(Collectors.toSet())
                : Set.of();
                
        model.addAttribute("quizzes", quizzes);
        model.addAttribute("doneQuizIds", doneQuizIds);
        model.addAttribute("userId", currentStudent != null ? currentStudent.getId() : null);
        
        return "student/classes/details";
    }

    /**
     * [WHAT] Chuyển đổi danh sách lớp học thô thành danh sách View Model hiển thị trên Dashboard sinh viên.
     * 
     * [WHY] Thực hiện các tính toán thống kê động cho từng môn học trong từng lớp: đếm số bài học, 
     * xác định bài tập sắp tới hạn nhất và trạng thái nộp bài tương ứng.
     * 
     * @param classes Danh sách các thực thể lớp học.
     * @param student Thực thể sinh viên để kiểm tra trạng thái bài làm.
     * @return Danh sách ClassSubjectView đã được xử lý.
     */
    private List<ClassSubjectView> buildClassSubjectViews(List<ClassRoom> classes, User student) {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();

        return classes.stream()
                .filter(classRoom -> classRoom != null && classRoom.getId() != null)
                .flatMap(classRoom -> {
                    if (classRoom.getSubjects() == null || classRoom.getSubjects().isEmpty()) {
                        return java.util.stream.Stream.empty();
                    }
                    
                    // [STEP 1] Xây dựng bản đồ ánh xạ Giáo viên cho từng môn học trong lớp
                    var teacherBySubjectId = classSubjectTeacherService.buildSubjectTeacherIdMap(classRoom.getId());
                    var teacherNameById = classSubjectTeacherService.getAssignmentsForClass(classRoom.getId()).stream()
                            .filter(a -> a.getTeacher() != null && a.getTeacher().getId() != null)
                            .collect(Collectors.toMap(a -> a.getTeacher().getId(), a -> a.getTeacher().getFullName(), (a, b) -> a));
                    String semesterValue = classRoom.getSemester() != null ? classRoom.getSemester().getValue() : null;

                    return classRoom.getSubjects().stream()
                            .filter(subject -> subject != null && subject.getId() != null)
                            .map(subject -> {
                                Long teacherId = teacherBySubjectId.get(subject.getId());
                                String teacherName = teacherId != null ? teacherNameById.get(teacherId) : null;

                                // Đếm số lượng bài học hiện có của môn
                                List<Lesson> lessons = lessonService.getLessonsBySubjectId(subject.getId());
                                int lessonCount = lessons.size();

                                // [STEP 2] Tìm kiếm bài tập sắp tới hạn nhất (Nearest Deadline)
                                List<Assignment> upcoming = assignmentRepository.findUpcomingByClassIdAndSubjectIdOrderByDeadline(classRoom.getId(), subject.getId(), LocalDateTime.now());
                                String upcomingTitle = null;
                                java.time.LocalDateTime upcomingDeadline = null;
                                String submissionStatus = null;

                                if (!upcoming.isEmpty()) {
                                    for (Assignment a : upcoming) {
                                        // Ưu tiên các bài tập có hạn chót trong tương lai
                                        if (a.getDeadline() != null && a.getDeadline().isAfter(now)) {
                                            upcomingTitle = a.getTitle();
                                            upcomingDeadline = a.getDeadline();

                                            // [STEP 3] Kiểm tra trạng thái nộp bài của sinh viên cho bài tập này
                                            var sub = submissionRepository.findByAssignment_AssignmentIdAndUser_IdAndClassRoom_Id(
                                                    a.getAssignmentId(), student.getId(), classRoom.getId());
                                            if (sub.isPresent()) {
                                                String s = sub.get().getStatus();
                                                submissionStatus = "RESUBMIT_ALLOWED".equalsIgnoreCase(s) ? "RESUBMIT_ALLOWED" : "SUBMITTED";
                                            } else {
                                                // Nếu chưa nộp, kiểm tra độ khẩn cấp (còn dưới 3 ngày)
                                                submissionStatus = a.getDeadline().isBefore(now.plusDays(3)) ? "DUE_SOON" : "PENDING";
                                            }
                                            break;
                                        }
                                    }
                                    
                                    // Xử lý trường hợp tất cả bài tập đều đã quá hạn nhưng sinh viên chưa nộp
                                    if (upcomingTitle == null && !upcoming.isEmpty()) {
                                        Assignment last = upcoming.get(0);
                                        upcomingTitle = last.getTitle();
                                        upcomingDeadline = last.getDeadline();
                                        var sub = submissionRepository.findByAssignment_AssignmentIdAndUser_IdAndClassRoom_Id(
                                                last.getAssignmentId(), student.getId(), classRoom.getId());
                                        submissionStatus = sub.isPresent() ? "SUBMITTED" : "OVERDUE";
                                    }
                                }

                                return new ClassSubjectView(
                                        classRoom.getId(),
                                        classRoom.getCode(),
                                        subject.getId(),
                                        subject.getName(),
                                        teacherName,
                                        semesterValue,
                                        lessonCount,
                                        upcomingTitle,
                                        upcomingDeadline,
                                        submissionStatus
                                );
                            });
                })
                .sorted(Comparator.comparing(ClassSubjectView::displayLabel, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /**
     * [WHAT] Tìm thực thể User (Giáo viên) phụ trách môn học cụ thể trong một lớp.
     * 
     * @param assignments Danh sách phân công của lớp.
     * @param subject Môn học cần tìm giáo viên.
     * @return Đối tượng User (Giáo viên) hoặc null nếu không tìm thấy.
     */
    private User resolveTeacherForSubject(List<com.example.project.entity.ClassSubjectTeacher> assignments, Subject subject) {
        if (assignments == null || subject == null || subject.getId() == null) {
            return null;
        }
        return assignments.stream()
                .filter(a -> a.getSubject() != null && Objects.equals(a.getSubject().getId(), subject.getId()))
                .map(com.example.project.entity.ClassSubjectTeacher::getTeacher)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    /**
     * [WHAT] Lấy môn học đầu tiên (theo thứ tự tên) trong danh sách môn học của lớp.
     * 
     * @param classRoom Thực thể lớp học.
     * @return Thực thể Subject đầu tiên hoặc null.
     */
    private Subject getDefaultSubject(ClassRoom classRoom) {
        if (classRoom.getSubjects() == null) {
            return null;
        }
        return classRoom.getSubjects().stream()
                .filter(subject -> subject != null && subject.getId() != null)
                .min(Comparator.comparing(Subject::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .orElse(null);
    }

    /**
     * [WHAT] Truy vấn thực thể môn học từ ID, đảm bảo môn học đó thực sự thuộc về lớp đang xét.
     * 
     * @param classRoom Thực thể lớp học.
     * @param subjectId ID môn học.
     * @return Thực thể Subject.
     * @throws IllegalArgumentException Nếu môn học không thuộc về lớp.
     */
    private Subject getSubjectFromClass(ClassRoom classRoom, Long subjectId) {
        return classRoom.getSubjects().stream()
                .filter(subject -> subject != null && Objects.equals(subject.getId(), subjectId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("This subject does not belong to the selected class."));
    }

}
