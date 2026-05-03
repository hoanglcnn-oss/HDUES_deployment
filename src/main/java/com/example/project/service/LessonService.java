package com.example.project.service;

import com.example.project.entity.Lesson;
import com.example.project.entity.Subject;
import com.example.project.repository.AssignmentRepository;
import com.example.project.repository.LessonRepository;
import com.example.project.repository.MaterialRepository;
import com.example.project.repository.QuizRepository;
import com.example.project.repository.SubmissionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * [WHAT] Service quản lý nội dung và cấu trúc các Bài học (Lesson) trong môn học.
 * 
 * [WHY] Hỗ trợ việc xây dựng lộ trình học tập bài bản, quản lý tài liệu đa phương tiện (YouTube), 
 * và đảm bảo tính toàn vẹn dữ liệu khi thay đổi cấu trúc bài học.
 * 
 * [ANNOTATIONS]
 * - @Service: Đăng ký bean nghiệp vụ.
 * - @RequiredArgsConstructor: Inject các repository quản lý tài liệu, bài tập, trắc nghiệm đính kèm bài học.
 */
@Service
@RequiredArgsConstructor
public class LessonService {
    private final LessonRepository lessonRepository;
    private final QuizRepository quizRepository;
    private final QuizService quizService;
    private final MaterialRepository materialRepository;
    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;

    /**
     * [WHAT] Chuẩn hóa và kiểm tra tính hợp lệ của đường dẫn video YouTube.
     * 
     * [WHY] Đảm bảo link cung cấp trỏ đúng đến một video thực tế, hỗ trợ nhiều định dạng 
     * (watch, embed, shorts, youtu.be) để hiển thị đồng nhất trên giao diện học tập.
     * 
     * @param rawUrl Đường dẫn video thô từ người dùng.
     * @return Đường dẫn đã được trim hoặc null nếu đầu vào trống.
     * @throws IllegalArgumentException Nếu định dạng URL không hợp lệ hoặc không phải từ YouTube.
     */
    public static String normalizeYouTubeUrlOrThrow(String rawUrl) {
        if (rawUrl == null) return null;
        String trimmed = rawUrl.trim();
        if (trimmed.isBlank()) return null;

        final URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Invalid URL format.");
        }

        String host = uri.getHost();
        if (host == null) {
            throw new IllegalArgumentException("Invalid URL format.");
        }
        host = host.toLowerCase();

        boolean isYouTube = host.equals("youtube.com")
                || host.endsWith(".youtube.com")
                || host.equals("youtu.be");
        if (!isYouTube) {
            throw new IllegalArgumentException("Only YouTube links are allowed (youtube.com or youtu.be).");
        }

        // Basic sanity: must contain a video id somewhere
        String path = uri.getPath() == null ? "" : uri.getPath();
        String query = uri.getQuery() == null ? "" : uri.getQuery();

        boolean hasId = false;
        if (host.equals("youtu.be")) {
            hasId = path.length() > 1;
        } else if (path.startsWith("/watch")) {
            hasId = query.contains("v=");
        } else if (path.startsWith("/embed/") || path.startsWith("/shorts/")) {
            hasId = path.split("/").length >= 3;
        }
        if (!hasId) {
            throw new IllegalArgumentException("YouTube link must point to a video (watch?v=..., youtu.be/..., /embed/... or /shorts/...).");
        }

        return trimmed;
    }

    /**
     * [WHAT] Lấy danh sách bài học của một môn học.
     * 
     * @param subjectId ID của môn học.
     * @return Danh sách Lesson sắp xếp theo thứ tự (lessonOrder).
     */
    public List<Lesson> getLessonsBySubjectId(Long subjectId) {
        return lessonRepository.findBySubject_IdOrderByLessonOrderAsc(Objects.requireNonNull(subjectId));
    }

    /**
     * [WHAT] Lấy thông tin chi tiết bài học theo ID.
     * 
     * @param id ID bài học.
     * @return Optional chứa thực thể Lesson nếu tồn tại.
     */
    public Optional<Lesson> getLessonById(Long id) {
        return lessonRepository.findById(Objects.requireNonNull(id));
    }

    /**
     * [WHAT] Tạo mới một bài học và tự động tính toán thứ tự hiển thị.
     * 
     * @param lesson Thực thể bài học mới.
     * @return Bài học đã lưu với ID và thứ tự mới.
     */
    @Transactional
    public Lesson createLesson(Lesson lesson) {
        if (lesson.getSubject() != null) {
            Long subjectId = lesson.getSubject().getId();
            if (subjectId == null) {
                throw new IllegalArgumentException("Lesson subject is required.");
            }
            List<Lesson> existing = lessonRepository.findBySubject_IdOrderByLessonOrderAsc(subjectId);
            String incomingTitle = lesson.getTitle() == null ? "" : lesson.getTitle().trim();
            boolean titleExists = !incomingTitle.isBlank() && existing.stream()
                    .map(Lesson::getTitle)
                    .filter(Objects::nonNull)
                    .anyMatch(t -> t.trim().equalsIgnoreCase(incomingTitle));
            if (titleExists) {
                throw new IllegalArgumentException("Lesson \"" + lesson.getTitle() + "\" already exists in this subject.");
            }
            int maxOrder = existing.stream()
                    .map(Lesson::getLessonOrder)
                    .filter(Objects::nonNull)
                    .mapToInt(Integer::intValue)
                    .max()
                    .orElse(0);
            lesson.setLessonOrder(maxOrder + 1);
        }
        lesson.setOverviewVideoUrl(normalizeYouTubeUrlOrThrow(lesson.getOverviewVideoUrl()));
        lesson.setId(null); // thêm dòng này
        return lessonRepository.save(lesson);
    }

    /**
     * [WHAT] Tạo bản nháp cho bài học tiếp theo của môn học.
     * [WHY] Tiết kiệm thời gian nhập liệu cho cán bộ đào tạo bằng cách tự động điền tiêu đề và thứ tự.
     * 
     * @param subject Thực thể môn học để xác định bài học cuối cùng.
     * @return Thực thể Lesson nháp với tiêu đề và thứ tự gợi ý.
     */
    public Lesson buildNextLessonDraft(Subject subject) {
        Lesson draft = new Lesson();
        draft.setSubject(subject);

        if (subject == null || subject.getId() == null) {
            draft.setTitle("Lesson 1");
            draft.setLessonOrder(1);
            draft.setStatus(Boolean.TRUE);
            return draft;
        }

        Long subjectId = subject.getId();
        Optional<Lesson> latestLessonOpt = lessonRepository.findTopBySubject_IdOrderByLessonOrderDesc(Objects.requireNonNull(subjectId));
        if (latestLessonOpt.isEmpty()) {
            draft.setTitle("Lesson 1");
            draft.setLessonOrder(1);
            draft.setStatus(Boolean.TRUE);
            return draft;
        }

        Lesson latestLesson = latestLessonOpt.get();
        int nextOrder = (latestLesson.getLessonOrder() == null ? 0 : latestLesson.getLessonOrder()) + 1;
        // New lesson should start clean; only auto-number by order.
        draft.setTitle("Lesson " + nextOrder);
        draft.setDescription("");
        draft.setStatus(Boolean.TRUE);
        draft.setLessonOrder(nextOrder);
        return draft;
    }

    /**
     * [WHAT] Kiểm tra bài học có thể xóa được hay không.
     * [WHY] Ràng buộc nghiệp vụ: Chỉ cho phép xóa bài học mới nhất của môn học 
     * để tránh làm đứt gãy lộ trình hoặc thứ tự bài giảng.
     * 
     * @param lessonId ID bài học cần kiểm tra.
     * @return true nếu là bài học cuối cùng của môn, ngược lại false.
     */
    public boolean canDeleteLesson(Long lessonId) {
        Lesson lesson = lessonRepository.findById(Objects.requireNonNull(lessonId))
                .orElseThrow(() -> new IllegalArgumentException("Lesson not found."));

        if (lesson.getSubject() == null || lesson.getSubject().getId() == null) {
            return false;
        }

        Long subjectId = lesson.getSubject().getId();
        return lessonRepository.findTopBySubject_IdOrderByLessonOrderDesc(Objects.requireNonNull(subjectId))
                .map(latestLesson -> latestLesson.getId().equals(lessonId))
                .orElse(false);
    }

    /**
     * [WHAT] Cập nhật thông tin bài học.
     * 
     * @param id ID bài học.
     * @param title Tiêu đề mới.
     * @param description Mô tả mới.
     * @param lessonOrder Thứ tự mới.
     * @param status Trạng thái mới.
     * @param overviewVideoUrl Link video YouTube mới.
     * @return Thực thể Lesson sau khi đã cập nhật.
     */
    @Transactional
    public Lesson updateLesson(Long id, String title, String description, Integer lessonOrder, Boolean status, String overviewVideoUrl) {
        Lesson lesson = lessonRepository.findById(Objects.requireNonNull(id))
                .orElseThrow(() -> new IllegalArgumentException("Invalid lesson Id: " + id));
        if (title != null && !title.isBlank()) lesson.setTitle(title);
        lesson.setDescription(description);
        if (lessonOrder != null) lesson.setLessonOrder(lessonOrder);
        if (status != null) lesson.setStatus(status);
        if (overviewVideoUrl != null) {
            lesson.setOverviewVideoUrl(normalizeYouTubeUrlOrThrow(overviewVideoUrl));
        }
        return lessonRepository.save(lesson);
    }

    /**
     * [WHAT] Cập nhật URL video giới thiệu.
     */
    @Transactional
    public Lesson updateOverviewVideoUrl(Long id, String overviewVideoUrl) {
        return updateLesson(id, null, null, null, null, overviewVideoUrl);
    }

    /**
     * [WHAT] Xóa bài học và tất cả tài nguyên liên quan.
     * 
     * [WHY] Đảm bảo dọn dẹp sạch sẽ các ràng buộc dữ liệu (Tài liệu, Bài tập, Bài nộp, Trắc nghiệm) 
     * trước khi xóa bài học chính để tránh lỗi vi phạm khóa ngoại.
     * 
     * @param id ID bài học cần xóa.
     */
    @Transactional
    public void deleteLesson(Long id) {
        if (!canDeleteLesson(id)) {
            throw new IllegalArgumentException("Only the newest lesson can be deleted.");
        }
        Long lessonId = Objects.requireNonNull(id, "lesson id is required");
        submissionRepository.deleteByAssignment_Lesson_Id(lessonId);
        assignmentRepository.deleteByLesson_Id(lessonId);
        materialRepository.deleteByLesson_Id(lessonId);
        if (quizRepository.existsByLesson_Id(id)) {
            quizService.deleteQuizzesByLessonId(lessonId);
        }
        lessonRepository.deleteById(lessonId);
    }

    // NOTE: keeping TITLE_NUMBER_PATTERN for potential future use (e.g., migrating legacy titles).
}