package com.example.project.service;

import com.example.project.dto.QuizRequest;
import com.example.project.dto.QuizResultResponse;
import com.example.project.dto.SubmitQuizRequest;
import com.example.project.dto.AnswerDetailResponse;
import com.example.project.entity.*;
import com.example.project.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.stream.Collectors;

/**
 * [WHAT] Service quản lý nghiệp vụ liên quan đến các bài kiểm tra trắc nghiệm
 * (Quiz).
 * 
 * [WHY] Chịu trách nhiệm cho toàn bộ vòng đời của một bài Quiz: từ việc thiết
 * lập cấu hình,
 * quản lý câu hỏi/đáp án, đến việc chấm điểm tự động và truy xuất kết quả cho
 * sinh viên.
 * 
 * [ANNOTATIONS]
 * - @Service: Đăng ký bean nghiệp vụ.
 */
@Service
public class QuizService {

    @Autowired
    private QuizRepository quizRepository;
    @Autowired
    private QuestionRepository questionRepository;
    @Autowired
    private AnswerOptionRepository answerOptionRepository;
    @Autowired
    private QuizAnswerRepository quizAnswerRepository;
    @Autowired
    private QuizResultRepository quizResultRepository;
    @Autowired
    private ClassRoomRepository classRoomRepository;
    @Autowired
    private LessonRepository lessonRepository;
    @Autowired
    private UserRepository userRepository;

    // ===== CRUD QUIZ =====

    /**
     * [WHAT] Tạo mới một bài trắc nghiệm.
     * 
     * @param request DTO chứa thông tin Quiz.
     * @return Thực thể Quiz đã lưu.
     */
    public Quiz createQuiz(QuizRequest request) {
        Quiz quiz = new Quiz();
        applyQuizMetadata(quiz, request);
        return quizRepository.save(quiz);
    }

    /**
     * [WHAT] Tìm bài Quiz theo ID.
     * 
     * @param id ID của bài Quiz.
     * @return Thực thể Quiz tìm được.
     * @throws RuntimeException Nếu không tìm thấy bài Quiz.
     */
    public Quiz getQuizById(Long id) {
        return quizRepository.findById(Objects.requireNonNull(id, "quiz id is required"))
                .orElseThrow(() -> new RuntimeException("Quiz not found"));
    }

    /**
     * [WHAT] Lấy toàn bộ danh sách Quiz.
     * 
     * @return Danh sách tất cả thực thể Quiz.
     */
    public List<Quiz> getAllQuizzes() {
        return quizRepository.findAll();
    }

    /**
     * [WHAT] Cập nhật thông tin cấu hình cho bài Quiz.
     * 
     * @param id      ID bài Quiz cần cập nhật.
     * @param request DTO chứa thông tin mới.
     * @return Thực thể Quiz sau khi cập nhật.
     */
    public Quiz updateQuiz(Long id, QuizRequest request) {
        Quiz quiz = getQuizById(id);
        applyQuizMetadata(quiz, request);
        return quizRepository.save(Objects.requireNonNull(quiz, "quiz is required"));
    }

    /**
     * [WHAT] Xóa bỏ một bài trắc nghiệm và toàn bộ dữ liệu liên quan.
     * 
     * [WHY] Đảm bảo dọn dẹp sạch sẽ các ràng buộc Database (câu trả lời, kết quả,
     * tùy chọn, câu hỏi)
     * trước khi xóa Quiz để tránh lỗi khóa ngoại.
     * 
     * @param id ID bài Quiz cần xóa.
     */
    @Transactional
    public void deleteQuiz(Long id) {
        if (id == null)
            throw new IllegalArgumentException("quiz id is required");

        quizAnswerRepository.deleteByQuiz_QuizId(id);
        quizResultRepository.deleteByQuiz_QuizId(id);

        List<Question> questions = questionRepository.findByQuiz_QuizId(id);
        if (questions != null) {
            for (Question q : questions) {
                if (q == null || q.getQuestionId() == null)
                    continue;
                answerOptionRepository.deleteByQuestion_QuestionId(q.getQuestionId());
            }
        }
        questionRepository.deleteByQuiz_QuizId(id);
        quizRepository.deleteById(id);
    }

    /**
     * [WHAT] Xóa tất cả các bài Quiz thuộc về một bài học.
     * 
     * @param lessonId ID bài học.
     */
    @Transactional
    public void deleteQuizzesByLessonId(Long lessonId) {
        List<Quiz> quizzes = quizRepository.findByLesson_Id(Objects.requireNonNull(lessonId, "lesson id is required"));
        if (quizzes == null || quizzes.isEmpty())
            return;

        for (Quiz quiz : quizzes) {
            if (quiz == null || quiz.getQuizId() == null)
                continue;
            Long quizId = quiz.getQuizId();

            // 1) remove dependent rows first
            quizAnswerRepository.deleteByQuiz_QuizId(quizId);
            quizResultRepository.deleteByQuiz_QuizId(quizId);

            // 2) remove options -> questions
            List<Question> questions = questionRepository.findByQuiz_QuizId(quizId);
            if (questions != null) {
                for (Question q : questions) {
                    if (q == null || q.getQuestionId() == null)
                        continue;
                    answerOptionRepository.deleteByQuestion_QuestionId(q.getQuestionId());
                }
            }
            questionRepository.deleteByQuiz_QuizId(quizId);

            // 3) finally remove quiz
            quizRepository.deleteById(Objects.requireNonNull(quizId, "quiz id is required"));
        }
    }

    /**
     * [WHAT] Xử lý việc nộp bài trắc nghiệm và chấm điểm tự động.
     * 
     * [WHY] Quy trình này thực hiện chấm điểm ngay lập tức sau khi nộp và lưu trữ
     * chi tiết để Review.
     * 
     * @param request DTO nộp bài.
     * @return Kết quả chấm điểm.
     */
    @Transactional
    public QuizResultResponse submitQuiz(SubmitQuizRequest request) {
        Long quizId = Objects.requireNonNull(request.getQuizId(), "quiz id is required");
        Long userId = Objects.requireNonNull(request.getUserId(), "user id is required");
        Long classId = Objects.requireNonNull(request.getClassId(), "class id is required");
        Quiz quiz = getQuizById(quizId);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
        ClassRoom classRoom = classRoomRepository.findById(classId)
                .orElseThrow(() -> new RuntimeException("Class not found"));

        // Kiểm tra đã làm chưa
        boolean alreadySubmitted = quizResultRepository
                .findByQuiz_QuizIdAndUser_Id(quizId, userId)
                .isPresent();
        if (alreadySubmitted) {
            throw new RuntimeException("You have already taken this quiz.");
        }

        List<Question> questions = questionRepository.findByQuiz_QuizId(quizId);
        Map<Long, Long> answers = request.getAnswers();

        int correct = 0;
        List<AnswerDetailResponse> details = new ArrayList<>();

        for (Question question : questions) {
            Long selectedOptionId = answers.get(question.getQuestionId());

            QuizAnswer quizAnswer = new QuizAnswer();
            quizAnswer.setQuiz(quiz);
            quizAnswer.setQuestion(question);
            quizAnswer.setUser(user);
            quizAnswer.setClassRoom(classRoom);

            boolean isCorrect = false;
            AnswerOption selectedOption = null;

            if (selectedOptionId != null) {
                selectedOption = answerOptionRepository.findById(selectedOptionId).orElse(null);
                if (selectedOption != null && Boolean.TRUE.equals(selectedOption.getIsTrue())) {
                    isCorrect = true;
                    correct++;
                }
            }

            // Lưu option được chọn
            quizAnswer.setSelectedOption(selectedOption);
            quizAnswerRepository.save(quizAnswer);

            // Tìm đáp án đúng
            AnswerOption correctOption = answerOptionRepository
                    .findByQuestion_QuestionId(question.getQuestionId())
                    .stream()
                    .filter(o -> Boolean.TRUE.equals(o.getIsTrue()))
                    .findFirst()
                    .orElse(null);

            AnswerDetailResponse detail = new AnswerDetailResponse();
            detail.setQuestionId(question.getQuestionId());
            detail.setQuestionTitle(question.getTitle());
            detail.setSelectedOptionId(selectedOptionId);
            detail.setCorrectOptionId(correctOption != null ? correctOption.getOptionId() : null);
            detail.setCorrect(isCorrect);
            details.add(detail);
            detail.setCorrectOptionText(correctOption != null ? correctOption.getAnswer() : null);
            detail.setSelectedOptionText(selectedOption != null ? selectedOption.getAnswer() : null);
        }

        double grade = questions.isEmpty() ? 0 : Math.round(((double) correct / questions.size()) * 10 * 100.0) / 100.0;

        QuizResult result = new QuizResult();
        result.setQuiz(quiz);
        result.setUser(user);
        result.setClassRoom(classRoom);
        result.setTotalGrade(grade);
        QuizResult saved = quizResultRepository.save(result);

        QuizResultResponse response = new QuizResultResponse();
        response.setQuizResultId(saved.getQuizResultId());
        response.setTotalGrade(grade);
        response.setTotalQuestions(questions.size());
        response.setCorrectAnswers(correct);
        response.setDetails(details);

        return response;
    }

    /**
     * [WHAT] Lấy chi tiết kết quả bài Quiz để xem lại.
     * 
     * @param quizId ID bài trắc nghiệm.
     * @param userId ID sinh viên.
     * @return Đối tượng chứa đầy đủ thông tin để render trang kết quả.
     */
    // Xem kết quả theo quiz + user
    public QuizResultResponse getResult(Long quizId, Long userId) {
        QuizResult result = quizResultRepository
                .findByQuiz_QuizIdAndUser_Id(quizId, userId)
                .orElseThrow(() -> new RuntimeException("Result not found"));

        List<Question> questions = questionRepository.findByQuiz_QuizId(quizId);
        List<QuizAnswer> quizAnswers = quizAnswerRepository
                .findByQuiz_QuizIdAndUser_Id(quizId, userId);

        Map<Long, QuizAnswer> answerMap = quizAnswers.stream()
                .collect(Collectors.toMap(
                        qa -> qa.getQuestion().getQuestionId(),
                        qa -> qa,
                        (a, b) -> a));

        int correct = 0;
        List<AnswerDetailResponse> details = new ArrayList<>();

        for (Question question : questions) {
            QuizAnswer qa = answerMap.get(question.getQuestionId());
            AnswerOption selectedOption = qa != null ? qa.getSelectedOption() : null;

            List<AnswerOption> allOptions = answerOptionRepository
                    .findByQuestion_QuestionId(question.getQuestionId());

            AnswerOption correctOption = allOptions.stream()
                    .filter(o -> Boolean.TRUE.equals(o.getIsTrue()))
                    .findFirst().orElse(null);

            boolean isCorrect = selectedOption != null
                    && Boolean.TRUE.equals(selectedOption.getIsTrue());
            if (isCorrect)
                correct++;

            // Map tất cả options sang OptionItem
            List<AnswerDetailResponse.OptionItem> optionItems = allOptions.stream()
                    .map(o -> new AnswerDetailResponse.OptionItem(
                            o.getOptionId(),
                            o.getAnswer(),
                            Boolean.TRUE.equals(o.getIsTrue())))
                    .collect(Collectors.toList());

            AnswerDetailResponse detail = new AnswerDetailResponse();
            detail.setQuestionId(question.getQuestionId());
            detail.setQuestionTitle(question.getTitle());
            detail.setSelectedOptionId(selectedOption != null ? selectedOption.getOptionId() : null);
            detail.setSelectedOptionText(selectedOption != null ? selectedOption.getAnswer() : null);
            detail.setCorrectOptionId(correctOption != null ? correctOption.getOptionId() : null);
            detail.setCorrectOptionText(correctOption != null ? correctOption.getAnswer() : null);
            detail.setCorrect(isCorrect);
            detail.setOptions(optionItems);
            details.add(detail);
        }

        QuizResultResponse response = new QuizResultResponse();
        response.setQuizResultId(result.getQuizResultId());
        response.setTotalGrade(result.getTotalGrade());
        response.setTotalQuestions(questions.size());
        response.setCorrectAnswers(correct);
        response.setDetails(details);
        return response;
    }

    /**
     * [WHAT] Cập nhật Metadata cho Quiz và xác thực ngữ cảnh lớp học.
     * 
     * @param quiz    Thực thể Quiz.
     * @param request DTO dữ liệu mới.
     */
    private void applyQuizMetadata(Quiz quiz, QuizRequest request) {
        if (request.getClassId() == null) {
            throw new IllegalArgumentException("Class is required.");
        }
        if (request.getLessonId() == null) {
            throw new IllegalArgumentException("Lesson is required.");
        }
        if (request.getDeadline() != null && request.getDeadline().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("Deadline must be in the future.");
        }
        if (request.getDurationMinutes() != null && request.getDurationMinutes() < 1) {
            throw new IllegalArgumentException("Duration must be at least 1 minute.");
        }

        ClassRoom classRoom = classRoomRepository
                .findById(Objects.requireNonNull(request.getClassId(), "class id is required"))
                .orElseThrow(() -> new IllegalArgumentException("Class not found."));
        Lesson lesson = lessonRepository
                .findById(Objects.requireNonNull(request.getLessonId(), "lesson id is required"))
                .orElseThrow(() -> new IllegalArgumentException("Lesson not found."));

        boolean lessonBelongsToClass = classRoom.getSubjects() != null
                && classRoom.getSubjects().stream()
                        .filter(Objects::nonNull)
                        .anyMatch(subject -> lesson.getSubject() != null
                                && Objects.equals(subject.getId(), lesson.getSubject().getId()));
        if (!lessonBelongsToClass) {
            throw new IllegalArgumentException("Selected lesson does not belong to the selected class.");
        }

        quiz.setClassRoom(classRoom);
        quiz.setLesson(lesson);
        quiz.setDeadline(request.getDeadline());
        quiz.setDurationMinutes(request.getDurationMinutes());
        quiz.setTitle(request.getTitle());
    }
}