package com.example.project.controller;

import com.example.project.entity.QuizResult;
import com.example.project.entity.Submission;
import com.example.project.entity.User;
import com.example.project.repository.QuizResultRepository;
import com.example.project.repository.SubmissionRepository;
import com.example.project.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * [WHAT] Controller quản lý và hiển thị bảng điểm cho Sinh viên.
 * 
 * [WHY] Cung cấp cái nhìn tổng hợp về kết quả học tập bao gồm điểm bài tập (Assignment) và điểm trắc nghiệm (Quiz), 
 * hỗ trợ phân loại, tìm kiếm và xem phản hồi chi tiết từ giáo viên.
 * 
 * [ANNOTATIONS]
 * - @Controller: Xử lý request web và render giao diện Thymeleaf.
 * - @RequestMapping("/student/grades"): Tiền tố URL cho phân hệ xem điểm của sinh viên.
 * - @RequiredArgsConstructor: Inject các repository cần thiết để truy vấn dữ liệu điểm.
 */
@Controller
@RequestMapping("/student/grades")
@RequiredArgsConstructor
public class StudentGradeController {

    /**
     * [WHAT] Record chứa thông tin hiển thị cho một mục điểm trong danh sách.
     */
    public record GradeListItem(
            String title,
            String subjectLabel,
            String subtitle,
            String type,
            String status,
            Double score,
            String dateLabel,
            LocalDateTime sortDate,
            String actionLabel,
            String actionUrl
    ) {
    }

    private static final String FILTER_ALL = "all";
    private static final String FILTER_QUIZ = "quiz";
    private static final String FILTER_ASSIGNMENT = "assignment";
    private static final int PAGE_SIZE = 5;

    private final SubmissionRepository submissionRepository;
    private final QuizResultRepository quizResultRepository;
    private final UserRepository userRepository;

    /**
     * [WHAT] Hiển thị trang sổ điểm (Gradebook) của sinh viên hiện tại.
     * 
     * [WHY] Tổng hợp dữ liệu từ cả hai nguồn Submission và QuizResult, thực hiện chuẩn hóa về một định dạng 
     * chung (GradeListItem) để hiển thị danh sách thống nhất, hỗ trợ phân trang và lọc theo loại điểm.
     * 
     * @param type Loại điểm cần lọc (all, quiz, assignment).
     * @param page Số trang hiện tại phục vụ phân trang thủ công.
     * @param model Đối tượng chứa dữ liệu điểm và thông tin phân trang.
     * @return Tên template "student/grades/index".
     */
    @GetMapping
    public String gradebook(@RequestParam(name = "type", required = false, defaultValue = FILTER_ALL) String type,
                            @RequestParam(name = "page", required = false, defaultValue = "1") int page,
                            Model model) {
        // [STEP 1] Lấy thông tin sinh viên hiện tại từ context bảo mật
        User student = getCurrentUser();
        if (student == null) {
            throw new IllegalArgumentException("You must be logged in to view grades.");
        }

        // [STEP 2] Truy vấn danh sách nộp bài tập và kết quả trắc nghiệm
        List<Submission> submissions = submissionRepository.findByUser_Id(student.getId()).stream()
                .sorted(Comparator.comparing(
                        (Submission submission) -> submission.getAssignment() != null ? submission.getAssignment().getDeadline() : null,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        List<QuizResult> quizResults = quizResultRepository.findByUser_Id(student.getId()).stream()
                .sorted(Comparator.comparing(
                        (QuizResult result) -> result.getQuiz() != null ? result.getQuiz().getDeadline() : null,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        // [STEP 3] Chuẩn hóa và lọc dữ liệu dựa trên 'type'
        String activeType = normalizeType(type);
        List<GradeListItem> filteredItems = buildGradeItems(submissions, quizResults, student).stream()
                .filter(item -> FILTER_ALL.equals(activeType) || item.type().equalsIgnoreCase(activeType))
                .toList();

        // [STEP 4] Thực hiện phân trang thủ công cho danh sách tổng hợp
        int totalItems = filteredItems.size();
        int totalPages = Math.max(1, (int) Math.ceil(totalItems / (double) PAGE_SIZE));
        int currentPage = Math.min(Math.max(page, 1), totalPages);
        int fromIndex = Math.min((currentPage - 1) * PAGE_SIZE, totalItems);
        int toIndex = Math.min(fromIndex + PAGE_SIZE, totalItems);
        List<GradeListItem> gradeItems = filteredItems.subList(fromIndex, toIndex);

        // [STEP 5] Đổ toàn bộ dữ liệu vào Model cho giao diện
        model.addAttribute("activeMenu", "grades");
        model.addAttribute("submissions", submissions);
        model.addAttribute("quizResults", quizResults);
        model.addAttribute("gradeItems", gradeItems);
        model.addAttribute("gradeItemCount", totalItems);
        model.addAttribute("activeType", activeType);
        model.addAttribute("currentPage", currentPage);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("hasPreviousPage", currentPage > 1);
        model.addAttribute("hasNextPage", currentPage < totalPages);
        model.addAttribute("previousPage", Math.max(1, currentPage - 1));
        model.addAttribute("nextPage", Math.min(totalPages, currentPage + 1));
        model.addAttribute("pageNumbers", buildPageNumbers(currentPage, totalPages));
        
        return "student/grades/index";
    }

    /**
     * [WHAT] Xem phản hồi chi tiết cho một bài tập đã nộp.
     * 
     * [WHY] Kiểm tra quyền sở hữu bài nộp để đảm bảo tính bảo mật (sinh viên không thể xem bài của người khác 
     * bằng cách thay đổi ID trên URL).
     * 
     * @param submissionId ID của bản ghi nộp bài (Submission).
     * @param model Model chứa thông tin chi tiết về bài tập, bài nộp và phản hồi.
     * @return Tên template "student/grades/assignment-feedback".
     */
    @GetMapping("/assignments/{submissionId}")
    public String assignmentFeedback(@PathVariable Long submissionId,
                                     Model model) {
        User student = getCurrentUser();
        if (student == null) {
            throw new IllegalArgumentException("You must be logged in to view grades.");
        }

        Submission submission = submissionRepository.findById(Objects.requireNonNull(submissionId))
                .orElseThrow(() -> new IllegalArgumentException("Submission not found."));

        // Round 1 Failed: ITGR08 - Student could view other students' submissions by guessing the ID in the URL.
        // Fix: Added explicit ownership check to ensure the submission belongs to the currently logged-in student.
        // [SECURITY] Ràng buộc bài nộp phải thuộc về sinh viên đang đăng nhập
        if (submission.getUser() == null || submission.getUser().getId() == null
                || !Objects.equals(submission.getUser().getId(), student.getId())) {
            throw new IllegalArgumentException("You do not have access to this submission.");
        }

        model.addAttribute("activeMenu", "grades");
        model.addAttribute("submission", submission);
        model.addAttribute("assignment", submission.getAssignment());
        model.addAttribute("classRoom", submission.getClassRoom());
        model.addAttribute("lesson", submission.getAssignment() != null ? submission.getAssignment().getLesson() : null);
        model.addAttribute("subject", submission.getAssignment() != null && submission.getAssignment().getLesson() != null
                ? submission.getAssignment().getLesson().getSubject()
                : null);
                
        return "student/grades/assignment-feedback";
    }

    /**
     * [WHAT] Chuyển đổi dữ liệu thô từ Submission và QuizResult sang danh sách GradeListItem đồng nhất.
     */
    private List<GradeListItem> buildGradeItems(List<Submission> submissions, List<QuizResult> quizResults, User student) {
        List<GradeListItem> assignmentItems = submissions.stream()
                .map(submission -> {
                    String title = submission.getAssignment() != null && submission.getAssignment().getTitle() != null
                            ? submission.getAssignment().getTitle()
                            : "Assignment";
                    String subjectLabel = submission.getAssignment() != null
                            && submission.getAssignment().getLesson() != null
                            && submission.getAssignment().getLesson().getSubject() != null
                            ? submission.getAssignment().getLesson().getSubject().getName()
                            : null;
                    String lessonTitle = submission.getAssignment() != null
                            && submission.getAssignment().getLesson() != null
                            && submission.getAssignment().getLesson().getTitle() != null
                            ? submission.getAssignment().getLesson().getTitle()
                            : "Lesson";
                    String detailLabel = (submission.getFeedback() != null && !submission.getFeedback().isBlank())
                            ? "Lecturer feedback available - " + lessonTitle
                            : "Individual submission - " + lessonTitle;
                    String status = submission.getGrade() != null ? "Graded" : "Pending";
                    LocalDateTime sortDate = submission.getGradedAt() != null
                            ? submission.getGradedAt()
                            : (submission.getAssignment() != null ? submission.getAssignment().getDeadline() : null);
                    String dateLabel = submission.getGradedAt() != null
                            ? "Graded " + formatDateTime(submission.getGradedAt())
                            : (submission.getAssignment() != null && submission.getAssignment().getDeadline() != null
                            ? "Due " + formatDateTime(submission.getAssignment().getDeadline())
                            : "No due date");
                    String actionLabel = submission.getAssignment() != null
                            && submission.getAssignment().getLesson() != null
                            && submission.getAssignment().getLesson().getSubject() != null
                            && submission.getClassRoom() != null
                            ? "View details"
                            : null;
                    String actionUrl = actionLabel != null
                            ? "/student/grades/assignments/" + submission.getSubmissionId()
                            : null;
                    return new GradeListItem(
                            title,
                            subjectLabel,
                            detailLabel,
                            "assignment",
                            status,
                            submission.getGrade(),
                            dateLabel,
                            sortDate,
                            actionLabel,
                            actionUrl
                    );
                })
                .toList();

        List<GradeListItem> quizItems = quizResults.stream()
                .map(result -> {
                    String subjectLabel = result.getQuiz() != null
                            && result.getQuiz().getLesson() != null
                            && result.getQuiz().getLesson().getSubject() != null
                            ? result.getQuiz().getLesson().getSubject().getName()
                            : null;
                    String lessonTitle = result.getQuiz() != null
                            && result.getQuiz().getLesson() != null
                            && result.getQuiz().getLesson().getTitle() != null
                            ? result.getQuiz().getLesson().getTitle()
                            : "Class-wide quiz";
                    String durationText = result.getQuiz() != null && result.getQuiz().getDurationMinutes() != null
                            ? result.getQuiz().getDurationMinutes() + " minutes"
                            : "Attempt submitted";
                    String title = result.getQuiz() != null && result.getQuiz().getQuizId() != null
                            ? "Quiz " + String.format("%02d", result.getQuiz().getQuizId())
                            : "Quiz";
                    LocalDateTime sortDate = result.getQuiz() != null ? result.getQuiz().getDeadline() : null;
                    return new GradeListItem(
                            title,
                            subjectLabel,
                            lessonTitle + " - " + durationText,
                            "quiz",
                            result.getTotalGrade() != null ? "Graded" : "Pending",
                            result.getTotalGrade(),
                            sortDate != null ? "Due " + formatDateTime(sortDate) : "No deadline",
                            sortDate,
                            result.getQuiz() != null ? "Review quiz" : null,
                            result.getQuiz() != null
                                    ? "/quiz/result/" + result.getQuiz().getQuizId() + "/user/" + student.getId() + "?returnTo=/student/grades"
                                    : null
                    );
                })
                .toList();

        return java.util.stream.Stream.concat(assignmentItems.stream(), quizItems.stream())
                .sorted(Comparator.comparing(
                        GradeListItem::sortDate,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    /**
     * [WHAT] Chuẩn hóa tham số lọc 'type'.
     */
    private String normalizeType(String type) {
        if (type == null || type.isBlank()) {
            return FILTER_ALL;
        }
        String normalized = type.trim().toLowerCase();
        return switch (normalized) {
            case FILTER_QUIZ -> FILTER_QUIZ;
            case FILTER_ASSIGNMENT -> FILTER_ASSIGNMENT;
            default -> FILTER_ALL;
        };
    }

    /**
     * [WHAT] Xây dựng danh sách các số trang để hiển thị trên thanh phân trang.
     */
    private List<Integer> buildPageNumbers(int currentPage, int totalPages) {
        if (totalPages <= 7) {
            return java.util.stream.IntStream.rangeClosed(1, totalPages).boxed().toList();
        }
        int start = Math.max(1, currentPage - 1);
        int end = Math.min(totalPages, currentPage + 1);
        if (currentPage <= 3) {
            start = 1;
            end = 4;
        } else if (currentPage >= totalPages - 2) {
            start = totalPages - 3;
            end = totalPages;
        }
        return java.util.stream.IntStream.rangeClosed(start, end).boxed().toList();
    }

    /**
     * [WHAT] Định dạng thời gian hiển thị thân thiện.
     */
    private String formatDateTime(LocalDateTime dateTime) {
        return dateTime != null ? dateTime.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy • HH:mm")) : "";
    }

    /**
     * [WHAT] Lấy thông tin người dùng hiện tại đang đăng nhập.
     * 
     * [WHY] Hỗ trợ nhiều cơ chế xác thực: Local User, OAuth2 (Google), và giả lập đăng nhập DevLogin.
     * 
     * @return Đối tượng User hoặc null nếu chưa đăng nhập.
     */
    private User getCurrentUser() {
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
        }
        return null;
    }
}
