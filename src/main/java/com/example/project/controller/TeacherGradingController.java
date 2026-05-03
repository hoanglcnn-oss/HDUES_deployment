package com.example.project.controller;

import com.example.project.entity.Assignment;
import com.example.project.entity.ClassRoom;
import com.example.project.entity.Lesson;
import com.example.project.entity.Submission;
import com.example.project.entity.Subject;
import com.example.project.entity.User;
import com.example.project.entity.Setting;
import com.example.project.entity.ClassSubjectTeacher;
import com.example.project.repository.AssignmentRepository;
import com.example.project.repository.SubmissionRepository;
import com.example.project.service.ClassRoomService;
import com.example.project.service.ClassSubjectTeacherService;
import com.example.project.service.LessonService;
import com.example.project.service.ProfileService;
import com.example.project.service.TeacherCourseContextService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * [WHAT] Controller xử lý việc chấm điểm và quản lý bài nộp (Submission) của
 * Giáo viên.
 * 
 * [WHY] Cung cấp trung tâm quản lý chấm điểm (Grading Hub), cho phép giáo viên
 * lọc bài nộp theo lớp,
 * môn học, học kỳ và thực hiện các thao tác chuyên sâu như chấm điểm, phản hồi
 * hoặc cho phép nộp lại.
 * 
 * [ANNOTATIONS]
 * - @Controller: Xử lý request web và render giao diện.
 * - @RequestMapping("/teacher/submissions"): Tiền tố URL cho phân hệ chấm điểm
 * của giáo viên.
 * - @RequiredArgsConstructor: Inject hàng loạt các service phục vụ logic chấm
 * điểm và ngữ cảnh khóa học.
 */
@Controller
@RequestMapping("/teacher/submissions")
@RequiredArgsConstructor
public class TeacherGradingController {

    /**
     * [WHAT] Record bổ trợ để hiển thị tùy chọn Lớp-Môn học trong dropdown.
     */
    private record ClassSubjectOption(
            String filterKey,
            Long classId,
            Long subjectId,
            String classCode,
            String subjectName) {
        private String label() {
            return subjectName != null && !subjectName.isBlank()
                    ? classCode + " - " + subjectName
                    : classCode;
        }
    }

    private final ProfileService profileService;
    private final ClassRoomService classRoomService;
    private final ClassSubjectTeacherService classSubjectTeacherService;
    private final LessonService lessonService;
    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;
    private final TeacherCourseContextService teacherCourseContextService;

    /**
     * [WHAT] Hiển thị trang trung tâm chấm điểm (Grading Hub).
     * 
     * [WHY] Tự động xác định học kỳ hiện tại và danh sách các lớp giáo viên đang
     * phụ trách để gợi ý
     * bộ lọc phù hợp, giúp giáo viên nhanh chóng tiếp cận các bài nộp cần chấm.
     * 
     * @param filterKey      Khóa kết hợp Lớp:Môn dùng để lọc bài nộp.
     * @param semesterId     ID học kỳ cần xem bài nộp.
     * @param model          Model chứa danh sách học kỳ, tùy chọn lớp và danh sách
     *                       tóm tắt bài tập.
     * @param authentication Thông tin giáo viên đang đăng nhập.
     * @return Tên template "teacher/grading/list".
     */
    @GetMapping
    public String gradingHub(@RequestParam(name = "filterKey", required = false) String filterKey,
            @RequestParam(name = "semesterId", required = false) Long semesterId,
            Model model,
            RedirectAttributes redirectAttributes,
            org.springframework.security.core.Authentication authentication) {
        // [STEP 1] Xác định thông tin giáo viên và học kỳ được chọn
        User teacher = profileService.getCurrentAppUser(authentication);
        List<Setting> semesters = classRoomService.getActiveSemesters();
        Setting latestSemester = classRoomService.getLatestSemester().orElse(null);
        Long selectedSemesterId = semesterId != null ? semesterId
                : (latestSemester != null ? latestSemester.getSettingId() : null);
        Setting currentSemester = semesters.stream()
                .filter(sem -> sem.getSettingId() != null && Objects.equals(sem.getSettingId(), selectedSemesterId))
                .findFirst()
                .orElse(latestSemester);

        model.addAttribute("semesters", semesters);
        model.addAttribute("selectedSemesterId", selectedSemesterId);
        model.addAttribute("currentSemester", currentSemester);

        // [STEP 2] Xây dựng danh sách các tùy chọn Lớp-Môn học dựa trên phân công của
        // giáo viên
        List<ClassSubjectTeacher> assignments = teacher != null
                ? classSubjectTeacherService.getAssignmentsForTeacher(teacher.getId(), selectedSemesterId)
                : List.of();
        List<ClassSubjectOption> classOptions = assignments.stream()
                .filter(a -> a.getClassRoom() != null && a.getClassRoom().getId() != null
                        && a.getSubject() != null && a.getSubject().getId() != null)
                .map(a -> new ClassSubjectOption(
                        buildFilterKey(a.getClassRoom().getId(), a.getSubject().getId()),
                        a.getClassRoom().getId(),
                        a.getSubject().getId(),
                        a.getClassRoom().getCode(),
                        a.getSubject().getName()))
                .sorted(Comparator.comparing(ClassSubjectOption::label, String.CASE_INSENSITIVE_ORDER))
                .toList();

        // [STEP 3] Phân giải tùy chọn đang được chọn để lấy ID lớp và môn thực tế
        ClassSubjectOption selectedOption = resolveSelectedOption(classOptions, filterKey);
        Long selectedClassId = selectedOption != null ? selectedOption.classId() : null;
        Long selectedSubjectId = selectedOption != null ? selectedOption.subjectId() : null;

        model.addAttribute("activeMenu", "submissions");
        model.addAttribute("classOptions", classOptions);
        model.addAttribute("selectedFilterKey", selectedOption != null ? selectedOption.filterKey() : null);
        model.addAttribute("selectedClassId", selectedClassId);
        model.addAttribute("selectedSubjectId", selectedSubjectId);
        model.addAttribute("selectedClassOption", selectedOption);

        if (selectedClassId == null) {
            model.addAttribute("assignmentSummaries", List.of());
            model.addAttribute("activeMenu", "submissions");
            return "teacher/grading/list";
        }

        // [STEP 4] Kiểm tra trạng thái lớp và lấy danh sách tóm tắt bài tập (đã sắp xếp
        // theo deadline)
        ClassRoom classRoom = classRoomService.getClassById(selectedClassId)
                .orElseThrow(() -> new IllegalArgumentException("Class not found."));
        if (!classRoomService.isActiveClass(classRoom)) {
            redirectAttributes.addFlashAttribute("errorMessage", "This class is inactive.");
            return "redirect:/teacher/submissions";
        }

        Subject selectedSubject = selectedSubjectId != null ? getSubjectFromClass(classRoom, selectedSubjectId) : null;
        // Round 1 Failed: Assignments were sorted by ID/Created Date, causing confusion
        // for teachers.
        // Fix: Updated buildAssignmentSummaries to sort by deadline ascending for
        // better tracking.
        List<AssignmentSummaryView> summaries = buildAssignmentSummaries(classRoom, selectedSubject);

        model.addAttribute("selectedClass", classRoom);
        model.addAttribute("selectedSubject", selectedSubject);
        model.addAttribute("assignmentSummaries", summaries);
        model.addAttribute("activeMenu", "submissions");
        return "teacher/grading/list";
    }

    /**
     * [WHAT] Hiển thị danh sách sinh viên và các bài nộp của một bài tập cụ thể
     * trong lớp.
     * 
     * [WHY] Tích hợp thanh điều hướng bài học (Course Sidebar) để giáo viên dễ dàng
     * chuyển đổi
     * giữa các bài tập trong cùng một môn học mà không cần quay lại trang chủ.
     * 
     * @param classId      ID của lớp học.
     * @param assignmentId ID của bài tập cần chấm điểm.
     * @param subjectId    (Tùy chọn) ID môn học phục vụ lọc ngữ cảnh.
     * @return Tên template "teacher/grading/assignment".
     */
    @GetMapping("/{classId}/assignments/{assignmentId}")
    public String assignmentGrading(@PathVariable Long classId,
            @PathVariable Long assignmentId,
            @RequestParam(name = "subjectId", required = false) Long subjectId,
            Model model,
            RedirectAttributes redirectAttributes,
            org.springframework.security.core.Authentication authentication) {
        // [STEP 1] Xác thực quyền truy cập của giáo viên vào lớp học
        User teacher = profileService.getCurrentAppUser(authentication);
        if (!classSubjectTeacherService.isTeacherAssignedToClass(classId, teacher.getId())) {
            throw new IllegalArgumentException("You do not have access to this class.");
        }

        ClassRoom classRoom = classRoomService.getClassById(classId)
                .orElseThrow(() -> new IllegalArgumentException("Class not found."));
        if (!classRoomService.isActiveClass(classRoom)) {
            redirectAttributes.addFlashAttribute("errorMessage", "This class is inactive.");
            return "redirect:/teacher/submissions";
        }

        // [STEP 2] Lấy thông tin bài tập và xác thực nó thuộc về lớp học này
        Assignment assignment = assignmentRepository.findById(Objects.requireNonNull(assignmentId))
                .orElseThrow(() -> new IllegalArgumentException("Assignment not found."));

        validateAssignmentBelongsToClass(classRoom, assignment);
        Subject selectedSubject = subjectId != null ? getSubjectFromClass(classRoom, subjectId) : null;
        if (selectedSubject != null && (assignment.getLesson() == null || assignment.getLesson().getSubject() == null
                || !Objects.equals(assignment.getLesson().getSubject().getId(), selectedSubject.getId()))) {
            throw new IllegalArgumentException("This assignment does not belong to the selected subject.");
        }

        // [STEP 3] Thu thập danh sách bài nộp và map với danh sách sinh viên trong lớp
        List<Submission> submissions = submissionRepository.findByClassRoom_IdAndAssignment_AssignmentId(classId,
                assignmentId);
        Map<Long, Submission> submissionByUserId = submissions.stream()
                .filter(submission -> submission.getUser() != null && submission.getUser().getId() != null)
                .collect(
                        Collectors.toMap(submission -> submission.getUser().getId(), Function.identity(), (a, b) -> a));

        List<StudentSubmissionRow> rows = classRoom.getStudents().stream()
                .sorted(Comparator.comparing(User::getFullName, String.CASE_INSENSITIVE_ORDER))
                .map(student -> StudentSubmissionRow.from(student, submissionByUserId.get(student.getId())))
                .toList();

        // [STEP 4] Đổ dữ liệu và bổ sung Sidebar cho khóa học
        model.addAttribute("activeMenu", "submissions");
        model.addAttribute("classRoom", classRoom);
        model.addAttribute("assignment", assignment);
        model.addAttribute("selectedSubject", subjectId != null ? getSubjectFromClass(classRoom, subjectId) : null);
        model.addAttribute("rows", rows);
        model.addAttribute("submittedCount", submissions.size());
        model.addAttribute("gradedCount",
                submissions.stream().filter(submission -> submission.getGrade() != null).count());

        Subject sidebarSubject = (assignment.getLesson() != null) ? assignment.getLesson().getSubject() : null;
        if (sidebarSubject != null && assignment.getLesson() != null) {
            teacherCourseContextService.addCourseSidebar(model, classRoom, sidebarSubject,
                    assignment.getLesson().getId());
        }

        return "teacher/grading/assignment";
    }

    /**
     * [WHAT] Lưu điểm số và phản hồi của giáo viên cho một bài nộp.
     * 
     * @param classId      ID lớp học.
     * @param assignmentId ID bài tập.
     * @param studentId    ID sinh viên được chấm điểm.
     * @param grade        Điểm số (Double).
     * @param feedback     Nội dung phản hồi/nhận xét.
     * @return Redirect về lại trang chấm điểm của bài tập đó.
     */
    @PostMapping("/{classId}/assignments/{assignmentId}/students/{studentId}/grade")
    public String saveGrade(@PathVariable Long classId,
            @PathVariable Long assignmentId,
            @PathVariable Long studentId,
            @RequestParam(name = "subjectId", required = false) Long subjectId,
            @RequestParam(name = "grade", required = false) Double grade,
            @RequestParam(name = "feedback", required = false) String feedback,
            RedirectAttributes redirectAttributes,
            org.springframework.security.core.Authentication authentication) {
        User teacher = profileService.getCurrentAppUser(authentication);
        if (!classSubjectTeacherService.isTeacherAssignedToClass(classId, teacher.getId())) {
            throw new IllegalArgumentException("You do not have access to this class.");
        }
        ClassRoom classRoomForGrade = classRoomService.getClassById(classId).orElse(null);
        if (classRoomForGrade == null || !classRoomService.isActiveClass(classRoomForGrade)) {
            redirectAttributes.addFlashAttribute("errorMessage", "This class is inactive.");
            return "redirect:/teacher/submissions";
        }

        Submission submission = submissionRepository
                .findByAssignment_AssignmentIdAndUser_IdAndClassRoom_Id(assignmentId, studentId, classId)
                .orElseThrow(() -> new IllegalArgumentException("Submission not found for this student."));

        // Cập nhật thông tin điểm số và trạng thái
        submission.setGrade(grade);
        submission.setFeedback(feedback != null ? feedback.trim() : null);
        submission.setGradedAt(LocalDateTime.now());
        submission.setStatus("GRADED");
        submissionRepository.save(submission);

        redirectAttributes.addFlashAttribute("successMessage", "Grade saved successfully.");
        return buildAssignmentRedirect(classId, assignmentId, subjectId);
    }

    /**
     * [WHAT] Cho phép sinh viên nộp lại bài tập bằng cách thay đổi trạng thái bài
     * nộp.
     * 
     * @return Redirect về trang danh sách bài nộp.
     */
    @PostMapping("/{classId}/assignments/{assignmentId}/students/{studentId}/allow-resubmission")
    public String allowResubmission(@PathVariable Long classId,
            @PathVariable Long assignmentId,
            @PathVariable Long studentId,
            @RequestParam(name = "subjectId", required = false) Long subjectId,
            RedirectAttributes redirectAttributes,
            org.springframework.security.core.Authentication authentication) {
        User teacher = profileService.getCurrentAppUser(authentication);
        if (!classSubjectTeacherService.isTeacherAssignedToClass(classId, teacher.getId())) {
            throw new IllegalArgumentException("You do not have access to this class.");
        }
        ClassRoom classRoomForResubmit = classRoomService.getClassById(classId).orElse(null);
        if (classRoomForResubmit == null || !classRoomService.isActiveClass(classRoomForResubmit)) {
            redirectAttributes.addFlashAttribute("errorMessage", "This class is inactive.");
            return "redirect:/teacher/submissions";
        }

        Submission submission = submissionRepository
                .findByAssignment_AssignmentIdAndUser_IdAndClassRoom_Id(assignmentId, studentId, classId)
                .orElseThrow(() -> new IllegalArgumentException("Submission not found for this student."));

        submission.setStatus("RESUBMIT_ALLOWED");
        submissionRepository.save(submission);

        redirectAttributes.addFlashAttribute("successMessage", "Student can now submit this assignment again.");
        return buildAssignmentRedirect(classId, assignmentId, subjectId);
    }

    /**
     * [WHAT] Xây dựng danh sách tóm tắt tiến độ chấm điểm của từng bài tập trong
     * lớp.
     */
    private List<AssignmentSummaryView> buildAssignmentSummaries(ClassRoom classRoom, Subject selectedSubject) {
        List<AssignmentSummaryView> summaries = new ArrayList<>();
        List<Lesson> lessons = new ArrayList<>();
        if (selectedSubject != null) {
            lessons.addAll(lessonService.getLessonsBySubjectId(selectedSubject.getId()));
        } else if (classRoom.getSubjects() != null) {
            classRoom.getSubjects()
                    .forEach(subject -> lessons.addAll(lessonService.getLessonsBySubjectId(subject.getId())));
        }

        for (Lesson lesson : lessons) {
            List<Assignment> assignments = assignmentRepository
                    .findByLesson_IdAndClassRoom_IdOrderByDeadlineAsc(lesson.getId(), classRoom.getId());
            for (Assignment assignment : assignments) {
                List<Submission> submissions = submissionRepository
                        .findByClassRoom_IdAndAssignment_AssignmentId(classRoom.getId(), assignment.getAssignmentId());
                long gradedCount = submissions.stream().filter(submission -> submission.getGrade() != null).count();
                summaries.add(new AssignmentSummaryView(
                        assignment.getAssignmentId(),
                        assignment.getTitle(),
                        lesson.getTitle(),
                        assignment.getDeadline(),
                        classRoom.getStudents().size(),
                        submissions.size(),
                        gradedCount));
            }
        }

        return summaries.stream()
                .sorted(Comparator
                        .comparing(AssignmentSummaryView::deadline, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(AssignmentSummaryView::title, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /**
     * [WHAT] Phân giải tùy chọn bộ lọc được chọn từ danh sách dropdown.
     */
    private ClassSubjectOption resolveSelectedOption(List<ClassSubjectOption> options, String filterKey) {
        if (options.isEmpty() || filterKey == null || filterKey.isBlank()) {
            return null;
        }
        return options.stream()
                .filter(option -> Objects.equals(option.filterKey(), filterKey))
                .findFirst()
                .orElse(null);
    }

    /**
     * [WHAT] Tạo khóa lọc duy nhất kết hợp Class ID và Subject ID.
     */
    private String buildFilterKey(Long classId, Long subjectId) {
        return classId + ":" + (subjectId != null ? subjectId : "");
    }

    /**
     * [WHAT] Lấy thực thể Subject từ danh sách môn học của lớp.
     */
    private Subject getSubjectFromClass(ClassRoom classRoom, Long subjectId) {
        if (classRoom.getSubjects() == null) {
            throw new IllegalArgumentException("This class has no subjects assigned.");
        }
        return classRoom.getSubjects().stream()
                .filter(subject -> subject != null && Objects.equals(subject.getId(), subjectId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("This subject does not belong to the selected class."));
    }

    /**
     * [WHAT] Tạo chuỗi redirect an toàn cho các tác vụ chấm điểm.
     */
    private String buildAssignmentRedirect(Long classId, Long assignmentId, Long subjectId) {
        String redirect = "redirect:/teacher/submissions/" + classId + "/assignments/" + assignmentId;
        return subjectId != null ? redirect + "?subjectId=" + subjectId : redirect;
    }

    /**
     * [WHAT] Xác thực tính hợp lệ của bài tập đối với lớp học được chọn.
     */
    private void validateAssignmentBelongsToClass(ClassRoom classRoom, Assignment assignment) {
        if (assignment.getClassRoom() == null
                || !Objects.equals(assignment.getClassRoom().getId(), classRoom.getId())) {
            throw new IllegalArgumentException("This assignment does not belong to the selected class.");
        }
        boolean belongsToClass = classRoom.getSubjects() != null
                && classRoom.getSubjects().stream()
                        .anyMatch(subject -> subject != null
                                && subject.getId() != null
                                && assignment.getLesson() != null
                                && assignment.getLesson().getSubject() != null
                                && Objects.equals(subject.getId(), assignment.getLesson().getSubject().getId()));
        if (!belongsToClass) {
            throw new IllegalArgumentException("This assignment does not belong to the selected class.");
        }
    }

    /**
     * [WHAT] View tóm tắt tình trạng nộp và chấm điểm của một bài tập.
     */
    private record AssignmentSummaryView(
            Long assignmentId,
            String title,
            String lessonTitle,
            LocalDateTime deadline,
            int totalStudents,
            int submittedCount,
            long gradedCount) {
    }

    /**
     * [WHAT] Dòng dữ liệu sinh viên dùng để hiển thị trên bảng chấm điểm.
     */
    private record StudentSubmissionRow(
            Long studentId,
            String fullName,
            String rollNumber,
            Submission submission) {
        private static StudentSubmissionRow from(User student, Submission submission) {
            return new StudentSubmissionRow(student.getId(), student.getFullName(), student.getRollNumber(),
                    submission);
        }
    }
}
