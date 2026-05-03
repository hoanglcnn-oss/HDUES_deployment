package com.example.project.service;

import com.example.project.dto.QuizResultResponse;
import com.example.project.dto.SubmitQuizRequest;
import com.example.project.entity.*;
import com.example.project.repository.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for QuizService.
 * Covers: submitQuiz
 */
@ExtendWith(MockitoExtension.class)
class QuizServiceTest {

    @Mock
    private QuizRepository quizRepository;

    @Mock
    private QuestionRepository questionRepository;

    @Mock
    private AnswerOptionRepository answerOptionRepository;

    @Mock
    private QuizAnswerRepository quizAnswerRepository;

    @Mock
    private QuizResultRepository quizResultRepository;

    @Mock
    private ClassRoomRepository classRoomRepository;

    @Mock
    private LessonRepository lessonRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private QuizService service;

    // --- Fixtures ---
    private Quiz quiz;
    private User user;
    private ClassRoom classRoom;
    private Question q1, q2;
    private AnswerOption optA1, optB1, optA2, optB2; // Q1: A correct, B wrong. Q2: A correct
    private SubmitQuizRequest request;

    @BeforeEach
    void setUp() {
        // Setup Quiz
        quiz = new Quiz();
        quiz.setQuizId(1L);
        quiz.setTitle("Test Quiz");

        // Setup User
        user = new User();
        user.setId(1L);
        user.setFullName("John Doe");

        // Setup ClassRoom
        classRoom = new ClassRoom();
        classRoom.setId(1L);
        classRoom.setCode("CLS01");

        // Setup Question 1
        q1 = new Question();
        q1.setQuestionId(1L);
        q1.setTitle("Question 1");
        q1.setQuiz(quiz);

        optA1 = new AnswerOption();
        optA1.setOptionId(1L);
        optA1.setQuestion(q1);
        optA1.setAnswer("Option A");
        optA1.setIsTrue(true);

        optB1 = new AnswerOption();
        optB1.setOptionId(2L);
        optB1.setQuestion(q1);
        optB1.setAnswer("Option B");
        optB1.setIsTrue(false);

        // Setup Question 2
        q2 = new Question();
        q2.setQuestionId(2L);
        q2.setTitle("Question 2");
        q2.setQuiz(quiz);

        optA2 = new AnswerOption();
        optA2.setOptionId(3L);
        optA2.setQuestion(q2);
        optA2.setAnswer("Option A");
        optA2.setIsTrue(true);

        optB2 = new AnswerOption();
        optB2.setOptionId(4L);
        optB2.setQuestion(q2);
        optB2.setAnswer("Option B");
        optB2.setIsTrue(false);

        // Setup Request
        request = new SubmitQuizRequest();
        request.setQuizId(1L);
        request.setUserId(1L);
        request.setClassId(1L);
    }

    // ========================================================================
    // submitQuiz Tests (SQM01–SQM12)
    // ========================================================================

    @Nested
    @DisplayName("submitQuiz")
    class SubmitQuizTests {

        // SQM01: All correct answers (normal flow)
        @Test
        @DisplayName("SQM01 - should return 100% grade when all answers are correct")
        void submitQuiz_allCorrect_returnsFullGrade() {
            // given - user selects correct option for both questions
            Map<Long, Long> answers = new HashMap<>();
            answers.put(1L, 1L); // Q1 → optA1 (correct)
            answers.put(2L, 3L); // Q2 → optA2 (correct)
            request.setAnswers(answers);

            when(quizRepository.findById(1L)).thenReturn(Optional.of(quiz));
            when(userRepository.findById(1L)).thenReturn(Optional.of(user));
            when(classRoomRepository.findById(1L)).thenReturn(Optional.of(classRoom));
            when(quizResultRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L)).thenReturn(Optional.empty());
            when(questionRepository.findByQuiz_QuizId(1L)).thenReturn(List.of(q1, q2));
            when(answerOptionRepository.findById(1L)).thenReturn(Optional.of(optA1));
            when(answerOptionRepository.findById(3L)).thenReturn(Optional.of(optA2));
            when(answerOptionRepository.findByQuestion_QuestionId(1L)).thenReturn(List.of(optA1, optB1));
            when(answerOptionRepository.findByQuestion_QuestionId(2L)).thenReturn(List.of(optA2, optB2));
            when(quizAnswerRepository.save(any(QuizAnswer.class))).thenAnswer(inv -> inv.getArgument(0));

            QuizResult savedResult = new QuizResult();
            savedResult.setQuizResultId(100L);
            savedResult.setQuiz(quiz);
            savedResult.setUser(user);
            savedResult.setClassRoom(classRoom);
            savedResult.setTotalGrade(100.0); // (2/2)*10*100/100 = 100.0
            when(quizResultRepository.save(any(QuizResult.class))).thenReturn(savedResult);

            // when
            QuizResultResponse response = service.submitQuiz(request);

            // then
            assertThat(response.getTotalGrade()).isEqualTo(10.0); // (2/2)*10 = 10.0
            assertThat(response.getCorrectAnswers()).isEqualTo(2);
            assertThat(response.getTotalQuestions()).isEqualTo(2);
        }

        // SQM02: All wrong answers
        @Test
        @DisplayName("SQM02 - should return 0% grade when all answers are wrong")
        void submitQuiz_allWrong_returnsZeroGrade() {
            // given - user selects wrong option for both questions
            Map<Long, Long> answers = new HashMap<>();
            answers.put(1L, 2L); // Q1 → optB1 (wrong)
            answers.put(2L, 4L); // Q2 → optB2 (wrong)
            request.setAnswers(answers);

            when(quizRepository.findById(1L)).thenReturn(Optional.of(quiz));
            when(userRepository.findById(1L)).thenReturn(Optional.of(user));
            when(classRoomRepository.findById(1L)).thenReturn(Optional.of(classRoom));
            when(quizResultRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L)).thenReturn(Optional.empty());
            when(questionRepository.findByQuiz_QuizId(1L)).thenReturn(List.of(q1, q2));
            when(answerOptionRepository.findById(2L)).thenReturn(Optional.of(optB1));
            when(answerOptionRepository.findById(4L)).thenReturn(Optional.of(optB2));
            when(answerOptionRepository.findByQuestion_QuestionId(1L)).thenReturn(List.of(optA1, optB1));
            when(answerOptionRepository.findByQuestion_QuestionId(2L)).thenReturn(List.of(optA2, optB2));
            when(quizAnswerRepository.save(any(QuizAnswer.class))).thenAnswer(inv -> inv.getArgument(0));

            QuizResult savedResult = new QuizResult();
            savedResult.setQuizResultId(100L);
            savedResult.setTotalGrade(10.0); // (2/2)*10 = 10.0
            when(quizResultRepository.save(any(QuizResult.class))).thenReturn(savedResult);

            // when
            QuizResultResponse response = service.submitQuiz(request);

            // then
            assertThat(response.getTotalGrade()).isEqualTo(0.0);
            assertThat(response.getCorrectAnswers()).isEqualTo(0);
            assertThat(response.getTotalQuestions()).isEqualTo(2);
        }

        // SQM03: Partial correct (boundary)
        @Test
        @DisplayName("SQM03 - should return 50% grade when 1 of 2 answers is correct")
        void submitQuiz_partialCorrect_returnsHalfGrade() {
            // given - user selects correct for Q1, wrong for Q2
            Map<Long, Long> answers = new HashMap<>();
            answers.put(1L, 1L); // Q1 → optA1 (correct)
            answers.put(2L, 4L); // Q2 → optB2 (wrong)
            request.setAnswers(answers);

            when(quizRepository.findById(1L)).thenReturn(Optional.of(quiz));
            when(userRepository.findById(1L)).thenReturn(Optional.of(user));
            when(classRoomRepository.findById(1L)).thenReturn(Optional.of(classRoom));
            when(quizResultRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L)).thenReturn(Optional.empty());
            when(questionRepository.findByQuiz_QuizId(1L)).thenReturn(List.of(q1, q2));
            when(answerOptionRepository.findById(1L)).thenReturn(Optional.of(optA1));
            when(answerOptionRepository.findById(4L)).thenReturn(Optional.of(optB2));
            when(answerOptionRepository.findByQuestion_QuestionId(1L)).thenReturn(List.of(optA1, optB1));
            when(answerOptionRepository.findByQuestion_QuestionId(2L)).thenReturn(List.of(optA2, optB2));
            when(quizAnswerRepository.save(any(QuizAnswer.class))).thenAnswer(inv -> inv.getArgument(0));

            QuizResult savedResult = new QuizResult();
            savedResult.setQuizResultId(102L);
            savedResult.setTotalGrade(50.0);
            when(quizResultRepository.save(any(QuizResult.class))).thenReturn(savedResult);

            // when
            QuizResultResponse response = service.submitQuiz(request);

            // then
            assertThat(response.getTotalGrade()).isEqualTo(5.0); // (1/2)*10 = 5.0
            assertThat(response.getCorrectAnswers()).isEqualTo(1);
            assertThat(response.getTotalQuestions()).isEqualTo(2);
        }

        // SQM04: No answers submitted (boundary)
        @Test
        @DisplayName("SQM04 - should return 0% grade when no answers submitted")
        void submitQuiz_noAnswers_returnsZeroGrade() {
            // given - empty answers map
            request.setAnswers(new HashMap<>());

            when(quizRepository.findById(1L)).thenReturn(Optional.of(quiz));
            when(userRepository.findById(1L)).thenReturn(Optional.of(user));
            when(classRoomRepository.findById(1L)).thenReturn(Optional.of(classRoom));
            when(quizResultRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L)).thenReturn(Optional.empty());
            when(questionRepository.findByQuiz_QuizId(1L)).thenReturn(List.of(q1, q2));
            when(answerOptionRepository.findByQuestion_QuestionId(1L)).thenReturn(List.of(optA1, optB1));
            when(answerOptionRepository.findByQuestion_QuestionId(2L)).thenReturn(List.of(optA2, optB2));
            when(quizAnswerRepository.save(any(QuizAnswer.class))).thenAnswer(inv -> inv.getArgument(0));

            QuizResult savedResult = new QuizResult();
            savedResult.setQuizResultId(103L);
            savedResult.setTotalGrade(0.0);
            when(quizResultRepository.save(any(QuizResult.class))).thenReturn(savedResult);

            // when
            QuizResultResponse response = service.submitQuiz(request);

            // then
            assertThat(response.getTotalGrade()).isEqualTo(0.0);
            assertThat(response.getCorrectAnswers()).isEqualTo(0);
        }

        // SQM05: Question skipped (not in answers map)
        @Test
        @DisplayName("SQM05 - should treat missing question as wrong answer")
        void submitQuiz_skippedQuestion_treatedAsWrong() {
            // given - only answer Q1, skip Q2
            Map<Long, Long> answers = new HashMap<>();
            answers.put(1L, 1L); // Q1 → optA1 (correct), Q2 not in map
            request.setAnswers(answers);

            when(quizRepository.findById(1L)).thenReturn(Optional.of(quiz));
            when(userRepository.findById(1L)).thenReturn(Optional.of(user));
            when(classRoomRepository.findById(1L)).thenReturn(Optional.of(classRoom));
            when(quizResultRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L)).thenReturn(Optional.empty());
            when(questionRepository.findByQuiz_QuizId(1L)).thenReturn(List.of(q1, q2));
            when(answerOptionRepository.findById(1L)).thenReturn(Optional.of(optA1));
            when(answerOptionRepository.findByQuestion_QuestionId(1L)).thenReturn(List.of(optA1, optB1));
            when(answerOptionRepository.findByQuestion_QuestionId(2L)).thenReturn(List.of(optA2, optB2));
            when(quizAnswerRepository.save(any(QuizAnswer.class))).thenAnswer(inv -> inv.getArgument(0));

            QuizResult savedResult = new QuizResult();
            savedResult.setQuizResultId(104L);
            savedResult.setTotalGrade(50.0);
            when(quizResultRepository.save(any(QuizResult.class))).thenReturn(savedResult);

            // when
            QuizResultResponse response = service.submitQuiz(request);

            // then
            assertThat(response.getTotalGrade()).isEqualTo(5.0); // (1/2)*10 = 5.0
            assertThat(response.getCorrectAnswers()).isEqualTo(1);
        }

        // SQM06: Selected option not found in DB (abnormal)
        @Test
        @DisplayName("SQM06 - should treat non-existent option as wrong answer")
        void submitQuiz_optionNotFound_treatedAsWrong() {
            // given - select option ID 999 (doesn't exist)
            Map<Long, Long> answers = new HashMap<>();
            answers.put(1L, 999L); // Q1 → option 999 (not found)
            request.setAnswers(answers);

            when(quizRepository.findById(1L)).thenReturn(Optional.of(quiz));
            when(userRepository.findById(1L)).thenReturn(Optional.of(user));
            when(classRoomRepository.findById(1L)).thenReturn(Optional.of(classRoom));
            when(quizResultRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L)).thenReturn(Optional.empty());
            when(questionRepository.findByQuiz_QuizId(1L)).thenReturn(List.of(q1));
            when(answerOptionRepository.findById(999L)).thenReturn(Optional.empty());
            when(answerOptionRepository.findByQuestion_QuestionId(1L)).thenReturn(List.of(optA1, optB1));
            when(quizAnswerRepository.save(any(QuizAnswer.class))).thenAnswer(inv -> inv.getArgument(0));

            QuizResult savedResult = new QuizResult();
            savedResult.setQuizResultId(105L);
            savedResult.setTotalGrade(0.0);
            when(quizResultRepository.save(any(QuizResult.class))).thenReturn(savedResult);

            // when
            QuizResultResponse response = service.submitQuiz(request);

            // then
            assertThat(response.getTotalGrade()).isEqualTo(0.0);
            assertThat(response.getCorrectAnswers()).isEqualTo(0);
        }

        // SQM07: Quiz not found (abnormal)
        @Test
        @DisplayName("SQM07 - should throw RuntimeException when quiz not found")
        void submitQuiz_quizNotFound_throwsRuntimeException() {
            // given
            request.setAnswers(new HashMap<>());
            when(quizRepository.findById(1L)).thenReturn(Optional.empty());

            // when / then
            assertThatThrownBy(() -> service.submitQuiz(request))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("Quiz not found");
        }

        // SQM08: User not found (abnormal)
        @Test
        @DisplayName("SQM08 - should throw RuntimeException when user not found")
        void submitQuiz_userNotFound_throwsRuntimeException() {
            // given
            request.setAnswers(new HashMap<>());
            when(quizRepository.findById(1L)).thenReturn(Optional.of(quiz));
            when(userRepository.findById(1L)).thenReturn(Optional.empty());

            // when / then
            assertThatThrownBy(() -> service.submitQuiz(request))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("User not found");
        }

        // SQM09: Class not found (abnormal)
        @Test
        @DisplayName("SQM09 - should throw RuntimeException when class not found")
        void submitQuiz_classNotFound_throwsRuntimeException() {
            // given
            request.setAnswers(new HashMap<>());
            when(quizRepository.findById(1L)).thenReturn(Optional.of(quiz));
            when(userRepository.findById(1L)).thenReturn(Optional.of(user));
            when(classRoomRepository.findById(1L)).thenReturn(Optional.empty());

            // when / then
            assertThatThrownBy(() -> service.submitQuiz(request))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("Class not found");
        }

        // SQM10: Already submitted (abnormal)
        @Test
        @DisplayName("SQM10 - should throw RuntimeException when user already submitted")
        void submitQuiz_alreadySubmitted_throwsRuntimeException() {
            // given
            request.setAnswers(new HashMap<>());
            when(quizRepository.findById(1L)).thenReturn(Optional.of(quiz));
            when(userRepository.findById(1L)).thenReturn(Optional.of(user));
            when(classRoomRepository.findById(1L)).thenReturn(Optional.of(classRoom));
            when(quizResultRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L))
                    .thenReturn(Optional.of(new QuizResult())); // already exists

            // when / then
            assertThatThrownBy(() -> service.submitQuiz(request))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("already taken this quiz");
        }

        // SQM11: null quizId (abnormal)
        @Test
        @DisplayName("SQM11 - should throw NullPointerException when quizId is null")
        void submitQuiz_nullQuizId_throwsNullPointerException() {
            // given
            request.setQuizId(null);

            // when / then
            assertThatThrownBy(() -> service.submitQuiz(request))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("quiz id is required");
        }

        // SQM12: null userId (abnormal)
        @Test
        @DisplayName("SQM12 - should throw NullPointerException when userId is null")
        void submitQuiz_nullUserId_throwsNullPointerException() {
            // given
            request.setUserId(null);

            // when / then
            assertThatThrownBy(() -> service.submitQuiz(request))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("user id is required");
        }
    }
}
