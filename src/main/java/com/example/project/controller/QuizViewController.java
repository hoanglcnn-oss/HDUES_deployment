package com.example.project.controller;

import com.example.project.dto.QuizRequest;
import com.example.project.dto.QuizResultResponse;
import com.example.project.entity.AnswerOption;
import com.example.project.entity.Question;
import com.example.project.entity.Quiz;
import com.example.project.entity.QuizResult;
import com.example.project.repository.AnswerOptionRepository;
import com.example.project.repository.QuestionRepository;
import com.example.project.repository.QuizAnswerRepository;
import com.example.project.repository.QuizResultRepository;
import com.example.project.service.ClassRoomService;
import com.example.project.service.LessonService;
import com.example.project.service.ProfileService;
import com.example.project.service.QuizService;
import com.example.project.service.TeacherCourseContextService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import com.example.project.entity.User;
import com.example.project.entity.ClassRoom;
import com.example.project.entity.Lesson;
import com.example.project.entity.Subject;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * [WHAT] Controller xử lý việc hiển thị giao diện và các luồng làm bài trắc
 * nghiệm (Quiz).
 * 
 * [WHY] Cung cấp các trang chức năng cho cả Giáo viên (tạo, sửa, xóa, xem bài
 * nộp) và Sinh viên
 * (xem intro, làm bài, xem kết quả). Phối hợp chặt chẽ với QuizController (API)
 * để xử lý dữ liệu.
 * 
 * [ANNOTATIONS]
 * - @Controller: Đánh dấu class là một Spring MVC Controller để xử lý các
 * request web và trả về View.
 * - @RequestMapping("/quiz"): Thiết lập tiền tố đường dẫn cho tất cả các
 * endpoint trong controller này.
 * - @Autowired: Tự động inject các Bean (Service/Repository) cần thiết từ
 * Spring Context vào các field để sử dụng logic nghiệp vụ và truy xuất dữ liệu.
 */
@Controller
@RequestMapping("/quiz")
public class QuizViewController {

    @Autowired
    private QuizService quizService;
    @Autowired
    private QuestionRepository questionRepository;
    @Autowired
    private AnswerOptionRepository answerOptionRepository;
    @Autowired
    private ProfileService profileService;
    @Autowired
    private QuizResultRepository quizResultRepository;
    @Autowired
    private QuizAnswerRepository quizAnswerRepository;
    @Autowired
    private ClassRoomService classRoomService;
    @Autowired
    private LessonService lessonService;
    @Autowired
    private TeacherCourseContextService teacherCourseContextService;

    /**
     * [WHAT] Điều hướng người dùng dựa trên vai trò khi truy cập vào root "/quiz".
     * 
     * [ANNOTATIONS]
     * - @GetMapping: Xử lý HTTP GET request đến đường dẫn gốc của Controller.
     * 
     * @param request Đối tượng HttpServletRequest để kiểm tra quyền hạn (role) của
     *                người dùng hiện tại.
     * @return Chuỗi lệnh redirect về trang danh sách lớp học tương ứng với vai trò
     *         (TEACHER/STUDENT) hoặc trang chủ nếu chưa xác định.
     */
    @GetMapping
    public String listQuiz(HttpServletRequest request) {
        if (request != null && request.isUserInRole("TEACHER")) {
            return "redirect:/teacher/classes";
        }
        if (request != null && request.isUserInRole("STUDENT")) {
            return "redirect:/student/classes";
        }
        return "redirect:/";
    }

    /**
     * [WHAT] Chuyển hướng sang giao diện quản lý bài học theo môn học.
     * 
     * [ANNOTATIONS]
     * - @PathVariable: Trích xuất biến 'subjectId' từ đường dẫn URL.
     * 
     * @param subjectId ID của môn học cần quản lý bài học.
     * @return Lệnh redirect tới trang quản lý bài học chính quy kèm theo tham số
     *         subjectId.
     */
    @GetMapping("/subject/{subjectId}")
    public String listBySubject(@PathVariable Long subjectId) {
        return "redirect:/training/manage-lessons?subjectId=" + subjectId;
    }

    /**
     * [WHAT] Hiển thị form tạo mới bài trắc nghiệm (Quiz).
     * 
     * [WHY] Yêu cầu classId và lessonId để đảm bảo bài Quiz được gán đúng ngữ cảnh
     * lớp và bài học.
     * Tự động tải danh sách môn học/bài học để giáo viên lựa chọn linh hoạt.
     * 
     * [ANNOTATIONS]
     * - @RequestParam: Trích xuất các ID ngữ cảnh từ URL.
     * 
     * @param classId   ID lớp học muốn tạo Quiz.
     * @param subjectId (Tùy chọn) ID môn học liên quan.
     * @param lessonId  ID bài học chứa bài trắc nghiệm.
     * @param model     Đối tượng Model để truyền danh mục dữ liệu xuống View.
     * @return Tên template "quiz/create" để hiển thị form.
     */
    @GetMapping("/create")
    public String createForm(
            @RequestParam(required = false) Long classId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Long lessonId,
            Model model) {
        if (classId == null || lessonId == null) {
            return "redirect:/teacher/classes";
        }

        ClassRoom classRoom = classRoomService.getClassById(classId)
                .orElseThrow(() -> new IllegalArgumentException("Class not found."));
        Lesson lesson = lessonService.getLessonById(lessonId)
                .orElseThrow(() -> new IllegalArgumentException("Lesson not found."));
        Long resolvedSubjectId = subjectId != null
                ? subjectId
                : (lesson.getSubject() != null ? lesson.getSubject().getId() : null);

        model.addAttribute("classId", classId);
        model.addAttribute("subjectId", resolvedSubjectId);
        model.addAttribute("lessonId", lessonId);
        model.addAttribute("selectedClassRoom", classRoom);
        model.addAttribute("selectedLesson", lesson);
        model.addAttribute("selectedSubject", lesson.getSubject());
        List<ClassRoom> availableClasses = classRoomService.getAllClassesForSelection();
        model.addAttribute("availableClasses", availableClasses);
        model.addAttribute("availableSubjectsByClass", buildSubjectOptionsByClass(availableClasses));
        model.addAttribute("availableLessonsByClass", buildLessonOptionsByClass(availableClasses));
        if (lesson.getSubject() != null) {
            teacherCourseContextService.addCourseSidebar(model, classRoom, lesson.getSubject(), lessonId);
        }
        model.addAttribute("activeMenu", "myclasses");
        return "quiz/create";
    }

    /**
     * [WHAT] Xử lý lưu bài Quiz mới từ form truyền thống.
     * 
     * [WHY] Sau khi tạo thành công, tự động điều hướng giáo viên quay lại đúng
     * trang chi tiết bài học
     * để tiếp tục công việc quản trị nội dung.
     * 
     * @param request DTO chứa thông tin bài Quiz (tiêu đề, hạn chót, thời lượng).
     * @return Chuỗi lệnh redirect về trang bài học hoặc danh sách lớp nếu có lỗi.
     */
    @PostMapping("/create")
    public String createQuiz(@ModelAttribute QuizRequest request) {
        Quiz quiz = quizService.createQuiz(request);
        if (quiz != null && quiz.getClassRoom() != null && quiz.getClassRoom().getId() != null
                && quiz.getLesson() != null && quiz.getLesson().getId() != null) {
            Long classId = quiz.getClassRoom().getId();
            Long lessonId = quiz.getLesson().getId();
            Long subjectId = quiz.getLesson().getSubject() != null ? quiz.getLesson().getSubject().getId() : null;
            if (subjectId != null) {
                return "redirect:/teacher/classes/" + classId + "/subjects/" + subjectId + "/lessons/" + lessonId;
            }
            return "redirect:/teacher/classes/" + classId + "/lessons/" + lessonId;
        }
        return "redirect:/teacher/classes";
    }

    /**
     * [WHAT] Xử lý yêu cầu xóa bài Quiz.
     * 
     * [WHY] Cần ngăn chặn việc xóa các bài Quiz đã có sinh viên thực hiện để bảo vệ
     * dữ liệu điểm số.
     * 
     * @param id                 ID của bài Quiz cần xóa.
     * @param returnTo           (Tùy chọn) URL quay lại sau khi thực hiện xong.
     * @param redirectAttributes Dùng để truyền thông báo lỗi nếu bài thi đã có
     *                           người nộp.
     * @return Redirect về trang lớp học hoặc bài học mẹ sau khi xóa thành công.
     */
    @GetMapping("/delete/{id}")
    public String deleteQuiz(@PathVariable Long id,
            @RequestParam(name = "returnTo", required = false) String returnTo,
            RedirectAttributes redirectAttributes) {
        if (quizResultRepository.existsByQuiz_QuizId(id)) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "This quiz already has submissions, so it cannot be deleted.");
        } else {
            Quiz quiz = quizService.getQuizById(id);
            Long classId = quiz.getClassRoom() != null ? quiz.getClassRoom().getId() : null;
            Long lessonId = quiz.getLesson() != null ? quiz.getLesson().getId() : null;
            Long subjectId = (quiz.getLesson() != null && quiz.getLesson().getSubject() != null)
                    ? quiz.getLesson().getSubject().getId()
                    : null;
            quizService.deleteQuiz(id);
            redirectAttributes.addFlashAttribute("successMessage", "Quiz deleted successfully.");
            if (classId != null && subjectId != null && lessonId != null) {
                return "redirect:/teacher/classes/" + classId + "/subjects/" + subjectId + "/lessons/" + lessonId;
            }
            if (classId != null)
                return "redirect:/teacher/classes/" + classId;
        }

        // [WHY] Logic Fallback: Trong một số trường hợp Quiz bị lỗi metadata hoặc xóa
        // không thành công,
        // cần cố gắng xác định lại ngữ cảnh (Class/Lesson) từ database để đưa giáo viên
        // quay lại đúng trang bài học.
        Quiz quiz = quizService.getQuizById(id);
        if (quiz != null && quiz.getClassRoom() != null && quiz.getLesson() != null) {
            Long classId = quiz.getClassRoom().getId();
            Long subjectId = quiz.getLesson().getSubject() != null ? quiz.getLesson().getSubject().getId() : null;
            Long lessonId = quiz.getLesson().getId();
            if (classId != null && subjectId != null && lessonId != null) {
                return "redirect:/teacher/classes/" + classId + "/subjects/" + subjectId + "/lessons/" + lessonId;
            }
        }
        return "redirect:/teacher/classes";
    }

    /**
     * [WHAT] Chuyển hướng người dùng dựa trên vai trò đến đúng lớp và bài học.
     */
    @GetMapping("/class/{classId}/lesson/{lessonId}")
    public String listByClassAndLesson(
            @PathVariable Long classId,
            @PathVariable Long lessonId,
            HttpServletRequest request) {
        if (request != null && request.isUserInRole("STUDENT")) {
            return "redirect:/student/classes/" + classId;
        }
        Lesson lesson = lessonService.getLessonById(lessonId).orElse(null);
        Long subjectId = (lesson != null && lesson.getSubject() != null) ? lesson.getSubject().getId() : null;
        if (subjectId != null) {
            return "redirect:/teacher/classes/" + classId + "/subjects/" + subjectId + "/lessons/" + lessonId;
        }
        return "redirect:/teacher/classes/" + classId;
    }

    /**
     * [WHAT] Hiển thị form chỉnh sửa bài Quiz.
     * 
     * [WHY] Nếu bài Quiz đã có sinh viên thực hiện (nộp bài), việc chỉnh sửa sẽ bị
     * khóa
     * để đảm bảo tính khách quan và bảo toàn dữ liệu điểm số đã chấm.
     * Logic bổ sung giúp xác định ngữ cảnh bài học để điều hướng quay lại đúng chỗ
     * nếu bị khóa.
     * 
     * @param id                 ID bài Quiz cần sửa.
     * @param model              Đối tượng Model truyền dữ liệu xuống View.
     * @param redirectAttributes Dùng để truyền thông báo lỗi nếu bài thi bị khóa.
     * @return Tên template "quiz/edit" hoặc lệnh redirect về trang bài học/lớp học
     *         nếu bị khóa.
     */
    @GetMapping("/edit/{id}")
    public String editForm(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        if (quizResultRepository.existsByQuiz_QuizId(id)) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "This quiz already has submissions, so editing is locked.");
            Quiz quiz = quizService.getQuizById(id);
            if (quiz != null && quiz.getClassRoom() != null && quiz.getLesson() != null) {
                Long classId = quiz.getClassRoom().getId();
                Long lessonId = quiz.getLesson().getId();
                Long subjectId = quiz.getLesson().getSubject() != null ? quiz.getLesson().getSubject().getId() : null;
                if (classId != null && lessonId != null && subjectId != null) {
                    return "redirect:/teacher/classes/" + classId + "/subjects/" + subjectId + "/lessons/" + lessonId;
                }
                if (classId != null) {
                    return "redirect:/teacher/classes/" + classId;
                }
            }
            return "redirect:/teacher/classes";
        }
        Quiz quiz = quizService.getQuizById(id);
        List<ClassRoom> availableClasses = classRoomService.getAllClassesForSelection();
        model.addAttribute("quiz", quiz);
        model.addAttribute("availableClasses", availableClasses);
        model.addAttribute("availableSubjectsByClass", buildSubjectOptionsByClass(availableClasses));
        model.addAttribute("availableLessonsByClass", buildLessonOptionsByClass(availableClasses));
        if (quiz.getClassRoom() != null && quiz.getLesson() != null && quiz.getLesson().getSubject() != null) {
            teacherCourseContextService.addCourseSidebar(model, quiz.getClassRoom(), quiz.getLesson().getSubject(),
                    quiz.getLesson().getId());
        }
        model.addAttribute("activeMenu", "myclasses");
        return "quiz/edit";
    }

    /**
     * [WHAT] Điều hướng người dùng dựa trên vai trò khi truy cập lớp học cụ thể.
     * 
     * @param classId ID của lớp học cần truy cập.
     * @param request Đối tượng request để kiểm tra role (STUDENT/TEACHER).
     * @return Redirect tới trang chi tiết lớp tương ứng cho từng vai trò.
     */
    @GetMapping("/class/{classId}")
    public String listByClass(@PathVariable Long classId, HttpServletRequest request) {
        if (request != null && request.isUserInRole("STUDENT")) {
            return "redirect:/student/classes/" + classId;
        }
        return "redirect:/teacher/classes/" + classId;
    }

    /**
     * [WHAT] Trang trung tâm quản lý Quiz của giáo viên.
     * 
     * @return Redirect tới "/teacher/classes" (trang chủ quản lý của giáo viên).
     */
    @GetMapping("/teacher/quizzes")
    public String teacherQuizHub() {
        return "redirect:/teacher/classes";
    }

    /**
     * [WHAT] Trang trung tâm học tập Quiz của sinh viên.
     * 
     * @return Redirect tới "/student/classes" (trang chủ học tập của sinh viên).
     */
    @GetMapping("/student/quizzes")
    public String studentQuizHub() {
        return "redirect:/student/classes";
    }

    /**
     * [WHAT] Trang giới thiệu bài Quiz trước khi làm bài (Dành cho Sinh viên).
     * 
     * [WHY] Kiểm tra hạn chót (deadline) và trạng thái đã nộp trước đó để ngăn chặn
     * việc làm bài quá hạn hoặc nộp nhiều lần.
     * 
     * @param id             ID bài Quiz cần thực hiện.
     * @param returnTo       (Tùy chọn) URL quay lại sau khi xem xong.
     * @param model          Đối tượng Model để truyền thông tin bài thi và số lượng
     *                       câu hỏi.
     * @param authentication Thông tin sinh viên đang đăng nhập để kiểm tra lịch sử
     *                       làm bài.
     * @return Tên template "quiz/intro" hoặc lệnh redirect tới trang kết quả nếu
     *         sinh viên đã thực hiện bài thi này.
     */
    @GetMapping("/intro/{id}")
    public String quizIntro(@PathVariable Long id,
            @RequestParam(name = "returnTo", required = false) String returnTo,
            Model model,
            Authentication authentication) {
        Quiz quiz = quizService.getQuizById(id);
        Long userId = profileService.getCurrentAppUser(authentication).getId();
        String safeReturnTo = sanitizeReturnTo(returnTo);

        // [STEP 1] Kiểm tra hạn chót của bài thi
        if (quiz.getDeadline() != null && LocalDateTime.now().isAfter(quiz.getDeadline())) {
            String back = safeReturnTo != null ? safeReturnTo : buildStudentFallbackBackUrl(quiz);
            return "redirect:" + appendQueryParam(back, "quizExpired", "true");
        }

        // [STEP 2] Kiểm tra nếu đã nộp bài rồi -> Điều hướng thẳng đến trang xem kết
        // quả
        boolean alreadySubmitted = quizResultRepository
                .findByQuiz_QuizIdAndUser_Id(id, userId).isPresent();
        if (alreadySubmitted) {
            String resultUrl = "/quiz/result/" + id + "/user/" + userId;
            if (safeReturnTo != null) {
                resultUrl += "?returnTo=" + URLEncoder.encode(safeReturnTo, StandardCharsets.UTF_8);
            }
            return "redirect:" + resultUrl;
        }

        // [STEP 3] Chuẩn bị dữ liệu hiển thị trang intro
        int questionCount = questionRepository.findByQuiz_QuizIdOrderByQuestionIdAsc(id).size();

        model.addAttribute("quiz", quiz);
        model.addAttribute("questionCount", questionCount);
        model.addAttribute("userId", userId);
        model.addAttribute("returnTo", safeReturnTo);

        populateSidebarData(model, quiz);

        return "quiz/intro";
    }

    /**
     * [WHAT] Trang thực hiện làm bài kiểm tra trắc nghiệm.
     * 
     * [WHY] Tải danh sách câu hỏi và tất cả các tùy chọn đáp án liên quan để hiển
     * thị trên giao diện làm bài.
     * 
     * @param id             ID bài Quiz đang thực hiện.
     * @param returnTo       (Tùy chọn) URL để quay lại nếu cần.
     * @param model          Đối tượng Model chứa danh sách câu hỏi và bản đồ các
     *                       tùy chọn đáp án.
     * @param authentication Thông tin người đang làm bài.
     * @return Tên template "quiz/do" hiển thị đề thi.
     */
    @GetMapping("/do/{id}")
    public String doQuiz(@PathVariable Long id,
            @RequestParam(name = "returnTo", required = false) String returnTo,
            Model model,
            Authentication authentication) {
        Quiz quiz = quizService.getQuizById(id);
        Long userId = profileService.getCurrentAppUser(authentication).getId();
        String safeReturnTo = sanitizeReturnTo(returnTo);

        // [STEP 1] Kiểm tra bảo mật cơ bản trước khi cho làm bài (Deadline và Trạng
        // thái nộp)
        if (quiz.getDeadline() != null && LocalDateTime.now().isAfter(quiz.getDeadline())) {
            String back = safeReturnTo != null ? safeReturnTo : buildStudentFallbackBackUrl(quiz);
            return "redirect:" + appendQueryParam(back, "quizExpired", "true");
        }

        boolean alreadySubmitted = quizResultRepository
                .findByQuiz_QuizIdAndUser_Id(id, userId).isPresent();
        if (alreadySubmitted) {
            String resultUrl = "/quiz/result/" + id + "/user/" + userId;
            if (safeReturnTo != null) {
                resultUrl += "?returnTo=" + URLEncoder.encode(safeReturnTo, StandardCharsets.UTF_8);
            }
            return "redirect:" + resultUrl;
        }

        // [STEP 2] Tải toàn bộ cấu trúc câu hỏi và đáp án từ Repository
        List<Question> questions = questionRepository.findByQuiz_QuizIdOrderByQuestionIdAsc(id);
        Map<Long, List<AnswerOption>> optionsMap = new HashMap<>();
        questions.forEach(q -> optionsMap.put(q.getQuestionId(),
                answerOptionRepository.findByQuestion_QuestionId(q.getQuestionId())));

        model.addAttribute("quiz", quiz);
        model.addAttribute("questions", questions);
        model.addAttribute("optionsMap", optionsMap);
        model.addAttribute("userId", userId);
        model.addAttribute("returnTo", safeReturnTo);

        populateSidebarData(model, quiz);

        return "quiz/do";
    }

    /**
     * [WHAT] Trang hiển thị kết quả chi tiết của một lần thực hiện bài Quiz.
     * 
     * @param quizId         ID của bài thi trắc nghiệm.
     * @param userId         ID của người dùng đã thực hiện bài thi.
     * @param returnTo       (Tùy chọn) URL để quay lại trang trước đó.
     * @param model          Đối tượng Model để truyền dữ liệu kết quả và thông tin
     *                       giao diện.
     * @param authentication Thông tin xác thực người dùng hiện tại (được Spring tự
     *                       động inject).
     * @param request        Đối tượng HttpServletRequest để kiểm tra quyền hạn của
     *                       người xem.
     * @return Tên template "quiz/result" để hiển thị điểm số và chi tiết câu trả
     *         lời.
     */
    @GetMapping("/result/{quizId}/user/{userId}")
    public String showResult(@PathVariable Long quizId,
            @PathVariable Long userId,
            @RequestParam(name = "returnTo", required = false) String returnTo,
            Model model,
            Authentication authentication,
            HttpServletRequest request) {
        // [STEP 1] Truy xuất dữ liệu kết quả từ service
        QuizResultResponse result = quizService.getResult(quizId, userId);
        Quiz quiz = quizService.getQuizById(quizId);

        // [STEP 2] Xác định vai trò người xem để thiết lập logic nút "Quay lại" linh
        // hoạt
        boolean isTeacherView = request.isUserInRole("TEACHER");
        String fallbackBackUrl = isTeacherView
                ? "/quiz/" + quizId + "/submissions"
                : buildStudentFallbackBackUrl(quiz);

        // [STEP 3] Chuẩn hóa và bảo mật URL quay lại
        String safeReturnTo = sanitizeReturnTo(returnTo);
        String backUrl = (safeReturnTo != null) ? safeReturnTo : fallbackBackUrl;

        String backLabel = isTeacherView ? "Back to Submissions" : "Back to Quizzes";
        if (!isTeacherView && backUrl != null && backUrl.startsWith("/student/grades")) {
            backLabel = "Back to My Grades";
        }

        model.addAttribute("result", result);
        model.addAttribute("quiz", quiz);
        model.addAttribute("userId", userId);
        model.addAttribute("classId", quiz.getClassRoom() != null ? quiz.getClassRoom().getId() : null);
        model.addAttribute("activeMenu", "quizzes");
        model.addAttribute("backUrl", backUrl);
        model.addAttribute("backLabel", backLabel);

        // [STEP 4] Cung cấp dữ liệu Sidebar để giữ ngữ cảnh bài học
        populateSidebarData(model, quiz);

        return "quiz/result";
    }

    /**
     * [WHAT] Chuẩn bị dữ liệu cho thanh bên (Sidebar) để điều hướng nhanh giữa các
     * bài học trong cùng một môn.
     * 
     * @param model Đối tượng Model để add các thuộc tính sidebar.
     * @param quiz  Đối tượng Quiz đang xử lý để lấy ngữ cảnh lớp và môn học liên
     *              quan.
     */
    private void populateSidebarData(Model model, Quiz quiz) {
        if (quiz != null && quiz.getLesson() != null && quiz.getLesson().getSubject() != null
                && quiz.getClassRoom() != null) {
            Long subjectId = quiz.getLesson().getSubject().getId();

            // Lấy danh sách bài học và sắp xếp theo thứ tự hiển thị (Order -> Title)
            List<Lesson> lessons = lessonService.getLessonsBySubjectId(subjectId).stream()
                    .sorted(Comparator
                            .comparing(Lesson::getLessonOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                            .thenComparing(Lesson::getTitle, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                    .collect(Collectors.toList());

            model.addAttribute("lessons", lessons);
            model.addAttribute("currentLessonId", quiz.getLesson().getId());
            model.addAttribute("classRoom", quiz.getClassRoom());
            model.addAttribute("selectedSubject", quiz.getLesson().getSubject());
        }
    }

    /**
     * [WHAT] Chuẩn hóa và bảo mật đường dẫn quay lại (ReturnTo URL), tránh lỗ hổng
     * Open Redirect.
     * 
     * @param returnTo Chuỗi URL thô nhận từ yêu cầu.
     * @return Chuỗi URL an toàn (chỉ chấp nhận đường dẫn nội bộ bắt đầu bằng '/')
     *         hoặc null nếu không hợp lệ.
     */
    private static String sanitizeReturnTo(String returnTo) {
        if (returnTo == null)
            return null;
        String trimmed = returnTo.trim();
        if (trimmed.isBlank())
            return null;

        // Ngăn chặn các URL tuyệt đối bên ngoài (phải bắt đầu bằng / và không được là
        // //)
        if (!trimmed.startsWith("/"))
            return null;
        if (trimmed.startsWith("//"))
            return null;
        return trimmed;
    }

    /**
     * [WHAT] Helper để thêm tham số truy vấn vào URL hiện có một cách an toàn.
     * 
     * @param url   URL gốc.
     * @param key   Tên tham số cần thêm.
     * @param value Giá trị của tham số (sẽ được mã hóa URL).
     * @return Chuỗi URL mới đã được nối tham số.
     */
    private static String appendQueryParam(String url, String key, String value) {
        if (url == null || url.isBlank())
            return "/";
        String separator = url.contains("?") ? "&" : "?";
        return url + separator + key + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /**
     * [WHAT] Tạo đường dẫn quay lại mặc định cho sinh viên dựa trên bài Quiz đang
     * tham chiếu.
     * 
     * @param quiz Đối tượng bài Quiz để xác định ngữ cảnh lớp và bài học.
     * @return Đường dẫn chi tiết bài học nếu đầy đủ thông tin, hoặc mặc định về
     *         danh sách lớp.
     */
    private static String buildStudentFallbackBackUrl(Quiz quiz) {
        if (quiz == null)
            return "/student/classes";
        Long classId = quiz.getClassRoom() != null ? quiz.getClassRoom().getId() : null;
        Long lessonId = quiz.getLesson() != null ? quiz.getLesson().getId() : null;
        Long subjectId = (quiz.getLesson() != null && quiz.getLesson().getSubject() != null)
                ? quiz.getLesson().getSubject().getId()
                : null;

        if (classId != null && lessonId != null && subjectId != null) {
            return "/student/classes/" + classId + "/subjects/" + subjectId + "/lessons/" + lessonId;
        }
        if (classId != null) {
            return "/student/classes/" + classId;
        }
        return "/student/classes";
    }

    /**
     * [WHAT] Trang xem lại chi tiết bài làm của sinh viên (Review Mode).
     * 
     * [WHY] Hiển thị rõ đáp án sinh viên đã chọn so với đáp án đúng của hệ thống để
     * hỗ trợ học tập.
     * 
     * @param quizId ID bài thi cần xem lại.
     * @param userId ID sinh viên đã thực hiện bài thi.
     * @param model  Đối tượng Model để truyền dữ liệu câu hỏi, đáp án và kết quả.
     * @return Tên template "quiz/review".
     */
    @GetMapping("/review/{quizId}/user/{userId}")
    public String reviewQuiz(@PathVariable Long quizId, @PathVariable Long userId, Model model) {
        QuizResultResponse result = quizService.getResult(quizId, userId);
        Quiz quiz = quizService.getQuizById(quizId);

        List<Question> questions = questionRepository.findByQuiz_QuizIdOrderByQuestionIdAsc(quizId);
        Map<Long, List<AnswerOption>> optionsMap = new HashMap<>();
        Map<Long, Long> selectedMap = new HashMap<>();

        // [STEP 1] Tải toàn bộ cấu trúc đề thi
        questions.forEach(q -> optionsMap.put(q.getQuestionId(),
                answerOptionRepository.findByQuestion_QuestionId(q.getQuestionId())));

        // [STEP 2] Ánh xạ đáp án sinh viên đã chọn để highlight trên giao diện xem lại
        quizAnswerRepository.findByQuiz_QuizIdAndUser_Id(quizId, userId).forEach(qa -> {
            if (qa.getSelectedOption() != null) {
                selectedMap.put(qa.getQuestion().getQuestionId(), qa.getSelectedOption().getOptionId());
            }
        });

        model.addAttribute("quiz", quiz);
        model.addAttribute("questions", questions);
        model.addAttribute("optionsMap", optionsMap);
        model.addAttribute("selectedMap", selectedMap);
        model.addAttribute("result", result);
        model.addAttribute("userId", userId);
        model.addAttribute("classId", quiz.getClassRoom() != null ? quiz.getClassRoom().getId() : null);
        return "quiz/review";
    }

    /**
     * [WHAT] Tạo bài Quiz đầy đủ (bao gồm Câu hỏi và Đáp án) thông qua một yêu cầu
     * AJAX duy nhất.
     * 
     * [WHY] Cung cấp trải nghiệm người dùng mượt mà hơn khi xây dựng nội dung bài
     * thi mà không cần load lại trang.
     * Thực hiện validate toàn bộ dữ liệu trước khi lưu xuống database.
     * 
     * [ANNOTATIONS]
     * - @ResponseBody: Chỉ định rằng kết quả trả về của method (Map) sẽ được
     * serialize trực tiếp thành JSON.
     * - @Transactional: Đảm bảo tính nhất quán của dữ liệu. Nếu việc lưu câu hỏi
     * hoặc đáp án thất bại ở bất kỳ bước nào, toàn bộ bài Quiz sẽ không được tạo để
     * tránh dữ liệu rác.
     * 
     * @param body Bản đồ dữ liệu JSON chứa toàn bộ cấu trúc Quiz, câu hỏi và các
     *             phương án.
     * @return Bản đồ kết quả chứa trạng thái 'success' (Boolean), 'classId',
     *         'lessonId' và 'message' (nếu có lỗi).
     */
    @PostMapping("/create-full")
    @ResponseBody
    @Transactional
    public Map<String, Object> createFull(@RequestBody Map<String, Object> body) {
        Map<String, Object> result = new HashMap<>();
        try {
            // [STEP 1] Phân giải và validate các tham số cơ bản của Quiz (class, lesson,
            // deadline, duration)
            QuizRequest request = new QuizRequest();
            request.setClassId(parseNullableLong(body.get("classId")));
            request.setLessonId(parseNullableLong(body.get("lessonId")));

            if (request.getClassId() == null) {
                throw new IllegalArgumentException("Please select a class before creating the quiz.");
            }

            String deadlineStr = (String) body.get("deadline");
            if (deadlineStr != null && !deadlineStr.isBlank()) {
                request.setDeadline(LocalDateTime.parse(deadlineStr));
            }
            Object dur = body.get("durationMinutes");
            if (dur != null && !dur.toString().isBlank()) {
                request.setDurationMinutes(Integer.valueOf(dur.toString()));
            }

            String title = (String) body.get("title");
            request.setTitle(title != null ? title.trim() : null);

            // [STEP 2] Validate cấu trúc câu hỏi và phương án trả lời trước khi chạm vào DB
            List<Map<String, Object>> questions = asMapList(body.get("questions"));
            if (questions == null || questions.isEmpty()) {
                throw new IllegalArgumentException("Please add at least one question.");
            }
            for (Map<String, Object> q : questions) {
                String qTitle = (String) q.get("title");
                if (qTitle == null || qTitle.isBlank()) {
                    throw new IllegalArgumentException("Question title cannot be empty.");
                }
                List<Map<String, Object>> options = asMapList(q.get("options"));
                validateHasCorrectOption(qTitle, options);
            }

            // Validate các trường bắt buộc khác cho Quiz
            if (request.getTitle() == null || request.getTitle().isBlank()) {
                throw new IllegalArgumentException("Vui lòng nhập tên Quiz.");
            }

            // Validate deadline bắt buộc
            if (deadlineStr == null || deadlineStr.isBlank()) {
                throw new IllegalArgumentException("Vui lòng nhập deadline.");
            }

            // Validate duration bắt buộc
            if (dur == null || dur.toString().isBlank()) {
                throw new IllegalArgumentException("Vui lòng nhập thời gian làm bài.");
            }

            // [STEP 3] Lưu thực thể Quiz mẹ thông qua service
            Quiz quiz = quizService.createQuiz(request);

            // [STEP 4] Duyệt và lưu hàng loạt các câu hỏi và đáp án tương ứng
            for (Map<String, Object> q : questions) {
                Question question = new Question();
                question.setTitle((String) q.get("title"));
                question.setQuiz(quiz);
                questionRepository.save(question);

                List<Map<String, Object>> options = asMapList(q.get("options"));
                if (options != null) {
                    for (Map<String, Object> o : options) {
                        AnswerOption opt = new AnswerOption();
                        opt.setAnswer((String) o.get("answer"));
                        opt.setIsTrue(parseNullableBoolean(o.get("isTrue")));
                        opt.setQuestion(question);
                        answerOptionRepository.save(opt);
                    }
                }
            }

            result.put("success", true);
            result.put("classId", quiz.getClassRoom() != null ? quiz.getClassRoom().getId() : request.getClassId());
            result.put("lessonId", quiz.getLesson() != null ? quiz.getLesson().getId() : request.getLessonId());
            result.put("subjectId",
                    quiz.getLesson() != null && quiz.getLesson().getSubject() != null
                            ? quiz.getLesson().getSubject().getId()
                            : null);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", e.getMessage());
        }
        return result;
    }

    /**
     * [WHAT] Cập nhật toàn bộ nội dung bài Quiz (Câu hỏi, Phương án) qua AJAX.
     * 
     * [WHY] Thực hiện logic "Reconciliation" (Đối soát): Cập nhật những gì thay
     * đổi,
     * tạo mới những câu hỏi/đáp án mới và xóa những gì người dùng đã loại bỏ trên
     * giao diện.
     * 
     * [ANNOTATIONS]
     * - @Transactional: Đảm bảo tính nguyên tử của giao dịch cập nhật hàng loạt.
     * 
     * @param quizId ID của bài Quiz cần cập nhật.
     * @param body   Nội dung JSON chứa cấu trúc mới của Quiz.
     * @return Kết quả xử lý dưới dạng Map (JSON) chứa trạng thái và các ID liên
     *         quan.
     */
    @PostMapping("/{quizId}/save-full")
    @ResponseBody
    @Transactional
    public Map<String, Object> saveFull(@PathVariable Long quizId, @RequestBody Map<String, Object> body) {
        Map<String, Object> result = new HashMap<>();
        try {
            // [STEP 1] Chặn chỉnh sửa nếu đã có bài nộp để bảo toàn tính minh bạch của điểm
            // số
            if (quizResultRepository.existsByQuiz_QuizId(quizId)) {
                result.put("success", false);
                result.put("message", "This quiz already has submissions, so editing is locked.");
                return result;
            }

            // [STEP 2] Cập nhật thông tin cơ bản của Quiz thông qua service
            Quiz quiz = quizService.getQuizById(quizId);
            QuizRequest request = new QuizRequest();
            request.setClassId(parseNullableLong(body.get("classId")));
            request.setLessonId(parseNullableLong(body.get("lessonId")));
            String deadlineStr = body.get("deadline") != null ? body.get("deadline").toString() : null;
            if (deadlineStr != null && !deadlineStr.isBlank()) {
                request.setDeadline(LocalDateTime.parse(deadlineStr));
            }
            Object dur = body.get("durationMinutes");
            if (dur != null && !dur.toString().isBlank()) {
                request.setDurationMinutes(Integer.valueOf(dur.toString()));
            }

            // Đồng bộ tiêu đề mới
            String quizTitle = (String) body.get("title");
            request.setTitle(quizTitle != null ? quizTitle.trim() : null);

            quizService.updateQuiz(quizId, request);
            quiz = quizService.getQuizById(quizId);

            // [STEP 3] Đồng bộ hóa danh sách câu hỏi và đáp án (Logic Reconciliation)
            List<Question> existingQuestions = questionRepository.findByQuiz_QuizIdOrderByQuestionIdAsc(quizId);
            Map<Long, Question> existingQuestionMap = existingQuestions.stream()
                    .collect(Collectors.toMap(Question::getQuestionId, q -> q));

            List<Map<String, Object>> incomingQuestions = asMapList(body.get("questions"));
            List<Long> keptQuestionIds = new ArrayList<>();

            if (incomingQuestions != null) {
                for (Map<String, Object> qBody : incomingQuestions) {
                    // [STEP 3.1] Xử lý từng câu hỏi: Cập nhật nếu đã có, tạo mới nếu chưa
                    String title = qBody.get("title") != null ? qBody.get("title").toString().trim() : "";
                    if (title.isBlank())
                        continue;

                    Long questionId = qBody.get("questionId") != null && !qBody.get("questionId").toString().isBlank()
                            ? Long.valueOf(qBody.get("questionId").toString())
                            : null;

                    Question question = questionId != null ? existingQuestionMap.get(questionId) : null;
                    if (question == null) {
                        question = new Question();
                        question.setQuiz(quiz);
                    }
                    question.setTitle(title);
                    question = questionRepository.save(question);
                    keptQuestionIds.add(question.getQuestionId());

                    // [STEP 3.2] Đồng bộ danh sách tùy chọn (Options) cho câu hỏi hiện tại
                    List<AnswerOption> existingOptions = answerOptionRepository
                            .findByQuestion_QuestionId(question.getQuestionId());
                    Map<Long, AnswerOption> existingOptionMap = existingOptions.stream()
                            .collect(Collectors.toMap(AnswerOption::getOptionId, o -> o));
                    List<Long> keptOptionIds = new ArrayList<>();

                    List<Map<String, Object>> incomingOptions = asMapList(qBody.get("options"));
                    validateHasCorrectOption(title, incomingOptions);
                    if (incomingOptions != null) {
                        for (Map<String, Object> oBody : incomingOptions) {
                            String answer = oBody.get("answer") != null ? oBody.get("answer").toString().trim() : "";
                            if (answer.isBlank())
                                continue;

                            Long optionId = oBody.get("optionId") != null && !oBody.get("optionId").toString().isBlank()
                                    ? Long.valueOf(oBody.get("optionId").toString())
                                    : null;
                            AnswerOption option = optionId != null ? existingOptionMap.get(optionId) : null;
                            if (option == null) {
                                option = new AnswerOption();
                                option.setQuestion(question);
                            }
                            option.setAnswer(answer);
                            option.setNameOption(answer);
                            option.setIsTrue(parseNullableBoolean(oBody.get("isTrue")));
                            option = answerOptionRepository.save(option);
                            keptOptionIds.add(option.getOptionId());
                        }
                    }

                    // [STEP 3.3] Xóa các tùy chọn cũ không còn xuất hiện trong request
                    existingOptions.stream()
                            .filter(option -> !keptOptionIds.contains(option.getOptionId()))
                            .forEach(answerOptionRepository::delete);
                }
            }

            // [STEP 4] Xóa các câu hỏi cũ không còn xuất hiện trong danh sách mới
            existingQuestions.stream()
                    .filter(question -> !keptQuestionIds.contains(question.getQuestionId()))
                    .forEach(question -> {
                        answerOptionRepository.deleteByQuestion_QuestionId(question.getQuestionId());
                        questionRepository.delete(question);
                    });

            result.put("success", true);
            result.put("classId", quiz.getClassRoom() != null ? quiz.getClassRoom().getId() : null);
            result.put("lessonId", quiz.getLesson() != null ? quiz.getLesson().getId() : null);
            result.put("subjectId",
                    quiz.getLesson() != null && quiz.getLesson().getSubject() != null
                            ? quiz.getLesson().getSubject().getId()
                            : null);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", e.getMessage());
        }
        return result;
    }

    /**
     * [WHAT] Kiểm tra mỗi câu hỏi phải có ít nhất một đáp án đúng.
     * 
     * @param questionTitle Tiêu đề câu hỏi để báo lỗi chi tiết.
     * @param options       Danh sách các tùy chọn đáp án gửi lên.
     * @throws IllegalArgumentException nếu không tìm thấy bất kỳ đáp án đúng nào.
     */
    private void validateHasCorrectOption(String questionTitle, List<Map<String, Object>> options) {
        if (options == null || options.isEmpty()) {
            throw new IllegalArgumentException("Each question must have answer options.");
        }
        boolean hasCorrect = options.stream()
                .anyMatch(option -> Boolean.TRUE
                        .equals(parseNullableBoolean(option != null ? option.get("isTrue") : null)));
        if (!hasCorrect) {
            String safeTitle = questionTitle == null ? "" : questionTitle.trim();
            throw new IllegalArgumentException(
                    safeTitle.isBlank()
                            ? "Each question must have at least one correct answer."
                            : ("Question \"" + safeTitle + "\" must have at least one correct answer."));
        }
    }

    /**
     * [WHAT] Chuyển đổi giá trị sang kiểu Boolean linh hoạt từ các nguồn dữ liệu
     * khác nhau (String, Boolean).
     * 
     * @param value Giá trị đầu vào cần parse (Object).
     * @return Đối tượng Boolean tương ứng, mặc định là False nếu không hợp lệ.
     */
    private Boolean parseNullableBoolean(Object value) {
        if (value == null)
            return Boolean.FALSE;
        if (value instanceof Boolean b)
            return b;
        String raw = value.toString().trim();
        if (raw.isBlank())
            return Boolean.FALSE;
        return "true".equalsIgnoreCase(raw) || "1".equals(raw) || "yes".equalsIgnoreCase(raw);
    }

    /**
     * [WHAT] Hiển thị danh sách các bài nộp cho giáo viên của một bài Quiz cụ thể.
     * 
     * [WHY] Tính toán điểm trung bình và lọc sinh viên theo lớp để giáo viên có cái
     * nhìn tổng quan về kết quả của lớp mình dạy.
     * 
     * @param quizId ID của bài thi trắc nghiệm.
     * @param model  Đối tượng Model để truyền dữ liệu thống kê và danh sách bài
     *               nộp.
     * @return Tên template "quiz/submissions" để hiển thị dữ liệu bài nộp.
     */
    @GetMapping("/{quizId}/submissions")
    public String viewSubmissions(@PathVariable Long quizId, Model model) {
        Quiz quiz = quizService.getQuizById(quizId);

        // [STEP 1] Lấy danh sách học sinh thuộc lớp của bài Quiz này
        List<User> classStudents = quiz.getClassRoom() != null
                ? quiz.getClassRoom().getStudents()
                : new ArrayList<>();

        int totalStudents = classStudents.size();

        // [STEP 2] Lọc kết quả bài thi chỉ dành cho các học sinh thuộc lớp này
        List<QuizResult> submissions = quizResultRepository.findByQuiz_QuizId(quizId)
                .stream()
                .filter(r -> classStudents.stream()
                        .anyMatch(s -> s.getId().equals(r.getUser().getId())))
                .collect(Collectors.toList());

        // [STEP 3] Tính điểm trung bình của cả lớp cho bài thi này
        double avgGrade = submissions.stream()
                .mapToDouble(QuizResult::getTotalGrade)
                .average().orElse(0);

        model.addAttribute("quiz", quiz);
        model.addAttribute("submissions", submissions);
        model.addAttribute("totalStudents", totalStudents);
        model.addAttribute("avgGrade", avgGrade);
        model.addAttribute("classId", quiz.getClassRoom() != null ? quiz.getClassRoom().getId() : null);

        // Thiết lập URL quay lại an toàn theo ngữ cảnh
        String backUrl = "/teacher/classes";
        if (quiz.getClassRoom() != null && quiz.getLesson() != null) {
            Long classId = quiz.getClassRoom().getId();
            Long lessonId = quiz.getLesson().getId();
            Long subjectId = quiz.getLesson().getSubject() != null ? quiz.getLesson().getSubject().getId() : null;
            backUrl = subjectId != null
                    ? "/teacher/classes/" + classId + "/subjects/" + subjectId + "/lessons/" + lessonId
                    : "/teacher/classes/" + classId + "/lessons/" + lessonId;
        }
        model.addAttribute("backUrl", backUrl);
        model.addAttribute("backLabel", "Back to Lesson");
        model.addAttribute("activeMenu", "myclasses");

        return "quiz/submissions";
    }

    /**
     * [WHAT] Ép kiểu an toàn đối tượng sang danh sách Map để xử lý dữ liệu cấu trúc
     * động (JSON).
     * 
     * @param value Đối tượng cần ép kiểu (Object).
     * @return Danh sách các Map hoặc danh sách trống nếu không thể ép kiểu.
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> asMapList(Object value) {
        return value instanceof List<?> list ? (List<Map<String, Object>>) list : List.of();
    }

    /**
     * [WHAT] Ép kiểu an toàn từ Object sang Long phục vụ việc bóc tách ID từ
     * request.
     * 
     * @param value Giá trị đầu vào cần chuyển đổi.
     * @return Giá trị Long hoặc null nếu đầu vào trống hoặc không phải định dạng
     *         số.
     */
    private Long parseNullableLong(Object value) {
        if (value == null) {
            return null;
        }
        String raw = value.toString().trim();
        if (raw.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(raw);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * [WHAT] Xây dựng các tùy chọn bài học theo lớp để phục vụ dropdown động trên
     * giao diện (AJAX).
     * 
     * @param classes Danh sách các lớp học hiện có để lấy danh mục bài học liên
     *                quan.
     * @return Bản đồ với Key là Class ID và Value là danh sách các bài học đã được
     *         sắp xếp (id, title, subject).
     */
    private Map<Long, List<Map<String, Object>>> buildLessonOptionsByClass(List<ClassRoom> classes) {
        Map<Long, List<Map<String, Object>>> lessonsByClass = new HashMap<>();
        for (ClassRoom classRoom : classes) {
            if (classRoom == null || classRoom.getId() == null) {
                continue;
            }
            List<Map<String, Object>> lessons = classRoom.getSubjects() == null
                    ? List.of()
                    : classRoom.getSubjects().stream()
                            .filter(subject -> subject != null && subject.getId() != null)
                            .map(Subject::getId)
                            .distinct()
                            .flatMap(subjectId -> lessonService.getLessonsBySubjectId(subjectId).stream())
                            .sorted(java.util.Comparator
                                    .comparing((Lesson lesson) -> lesson.getSubject() != null
                                            ? lesson.getSubject().getName()
                                            : "", String.CASE_INSENSITIVE_ORDER)
                                    .thenComparing(Lesson::getLessonOrder,
                                            java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()))
                                    .thenComparing(Lesson::getTitle,
                                            java.util.Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                            .map(lesson -> {
                                Map<String, Object> lessonOption = new HashMap<>();
                                lessonOption.put("id", lesson.getId());
                                lessonOption.put("title", lesson.getTitle());
                                Map<String, Object> subjectOption = new HashMap<>();
                                if (lesson.getSubject() != null) {
                                    subjectOption.put("id", lesson.getSubject().getId());
                                    subjectOption.put("name", lesson.getSubject().getName());
                                }
                                lessonOption.put("subject", subjectOption);
                                return lessonOption;
                            })
                            .toList();
            lessonsByClass.put(classRoom.getId(), lessons);
        }
        return lessonsByClass;
    }

    /**
     * [WHAT] Xây dựng các tùy chọn môn học theo lớp phục vụ các menu chọn lọc động.
     * 
     * @param classes Danh sách lớp học cần lấy thông tin môn học.
     * @return Bản đồ với Key là Class ID và Value là danh sách các môn học (id,
     *         name, code).
     */
    private Map<Long, List<Map<String, Object>>> buildSubjectOptionsByClass(List<ClassRoom> classes) {
        Map<Long, List<Map<String, Object>>> subjectsByClass = new HashMap<>();
        for (ClassRoom classRoom : classes) {
            if (classRoom == null || classRoom.getId() == null) {
                continue;
            }
            List<Map<String, Object>> subjects = classRoom.getSubjects() == null
                    ? List.of()
                    : classRoom.getSubjects().stream()
                            .filter(subject -> subject != null && subject.getId() != null)
                            .sorted(java.util.Comparator.comparing(Subject::getName,
                                    java.util.Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                            .map(subject -> {
                                Map<String, Object> subjectOption = new HashMap<>();
                                subjectOption.put("id", subject.getId());
                                subjectOption.put("name", subject.getName());
                                subjectOption.put("code", subject.getCode());
                                return subjectOption;
                            })
                            .toList();
            subjectsByClass.put(classRoom.getId(), subjects);
        }
        return subjectsByClass;
    }
}
