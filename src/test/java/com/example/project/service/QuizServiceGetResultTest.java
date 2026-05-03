package com.example.project.service;

import com.example.project.dto.QuizResultResponse;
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
 * Covers: getResult (GRES01–GRES10)
 */
@ExtendWith(MockitoExtension.class)
class QuizServiceGetResultTest {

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
    private QuizResult quizResult;
    private Question q1, q2;
    private AnswerOption optA1, optB1, optC1, optD1;
    private AnswerOption optA2, optB2;
    private QuizAnswer quizAnswer1, quizAnswer2;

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

        // Setup QuizResult
        quizResult = new QuizResult();
        quizResult.setQuizResultId(100L);
        quizResult.setQuiz(quiz);
        quizResult.setUser(user);
        quizResult.setTotalGrade(75.0);

        // Setup Question 1 (multiple choice with 4 options)
        q1 = new Question();
        q1.setQuestionId(1L);
        q1.setTitle("Question 1: What is 2+2?");
        q1.setQuiz(quiz);

        optA1 = new AnswerOption(); optA1.setOptionId(1L); optA1.setQuestion(q1);
        optA1.setAnswer("3"); optA1.setIsTrue(false);
        optB1 = new AnswerOption(); optB1.setOptionId(2L); optB1.setQuestion(q1);
        optB1.setAnswer("4"); optB1.setIsTrue(true); // correct
        optC1 = new AnswerOption(); optC1.setOptionId(3L); optC1.setQuestion(q1);
        optC1.setAnswer("5"); optC1.setIsTrue(false);
        optD1 = new AnswerOption(); optD1.setOptionId(4L); optD1.setQuestion(q1);
        optD1.setAnswer("6"); optD1.setIsTrue(false);

        // Setup Question 2 (true/false style)
        q2 = new Question();
        q2.setQuestionId(2L);
        q2.setTitle("Question 2: The sky is blue.");
        q2.setQuiz(quiz);

        optA2 = new AnswerOption(); optA2.setOptionId(5L); optA2.setQuestion(q2);
        optA2.setAnswer("True"); optA2.setIsTrue(true); // correct
        optB2 = new AnswerOption(); optB2.setOptionId(6L); optB2.setQuestion(q2);
        optB2.setAnswer("False"); optB2.setIsTrue(false);

        // Setup QuizAnswers
        quizAnswer1 = new QuizAnswer();
        quizAnswer1.setAnswerId(101L);
        quizAnswer1.setQuiz(quiz);
        quizAnswer1.setQuestion(q1);
        quizAnswer1.setUser(user);
        quizAnswer1.setSelectedOption(optA1); // wrong answer

        quizAnswer2 = new QuizAnswer();
        quizAnswer2.setAnswerId(102L);
        quizAnswer2.setQuiz(quiz);
        quizAnswer2.setQuestion(q2);
        quizAnswer2.setUser(user);
        quizAnswer2.setSelectedOption(optA2); // correct answer
    }

    // ========================================================================
    // getResult Tests (GRES01–GRES10)
    // ========================================================================

    @Nested
    @DisplayName("getResult")
    class GetResultTests {

        // GRES01: Get result with mixed correct/wrong answers (normal)
        @Test
        @DisplayName("GRES01 - should return result with 1 correct, 1 wrong answer")
        void getResult_mixedAnswers_returnsCorrectDetails() {
            // given - user answered Q1 wrong, Q2 correct
            when(quizResultRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L))
                    .thenReturn(Optional.of(quizResult));
            when(questionRepository.findByQuiz_QuizId(1L)).thenReturn(List.of(q1, q2));
            when(quizAnswerRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L))
                    .thenReturn(List.of(quizAnswer1, quizAnswer2));
            when(answerOptionRepository.findByQuestion_QuestionId(1L))
                    .thenReturn(List.of(optA1, optB1, optC1, optD1));
            when(answerOptionRepository.findByQuestion_QuestionId(2L))
                    .thenReturn(List.of(optA2, optB2));

            // when
            QuizResultResponse response = service.getResult(1L, 1L);

            // then
            assertThat(response.getQuizResultId()).isEqualTo(100L);
            assertThat(response.getTotalGrade()).isEqualTo(75.0);
            assertThat(response.getTotalQuestions()).isEqualTo(2);
            assertThat(response.getCorrectAnswers()).isEqualTo(1);
            assertThat(response.getDetails()).hasSize(2);

            // Verify Q1 details (wrong answer)
            var q1Detail = response.getDetails().stream()
                    .filter(d -> d.getQuestionId().equals(1L))
                    .findFirst().orElseThrow();
            assertThat(q1Detail.getSelectedOptionId()).isEqualTo(1L);
            assertThat(q1Detail.getSelectedOptionText()).isEqualTo("3");
            assertThat(q1Detail.getCorrectOptionId()).isEqualTo(2L);
            assertThat(q1Detail.getCorrectOptionText()).isEqualTo("4");
            assertThat(q1Detail.isCorrect()).isFalse();
            assertThat(q1Detail.getOptions()).hasSize(4);

            // Verify Q2 details (correct answer)
            var q2Detail = response.getDetails().stream()
                    .filter(d -> d.getQuestionId().equals(2L))
                    .findFirst().orElseThrow();
            assertThat(q2Detail.getSelectedOptionId()).isEqualTo(5L);
            assertThat(q2Detail.isCorrect()).isTrue();
        }

        // GRES02: All correct answers
        @Test
        @DisplayName("GRES02 - should return 100% when all answers are correct")
        void getResult_allCorrect_returnsFullScore() {
            // given - user answered both correctly
            quizAnswer1.setSelectedOption(optB1); // Q1: correct
            quizAnswer2.setSelectedOption(optA2); // Q2: correct
            quizResult.setTotalGrade(100.0);

            when(quizResultRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L))
                    .thenReturn(Optional.of(quizResult));
            when(questionRepository.findByQuiz_QuizId(1L)).thenReturn(List.of(q1, q2));
            when(quizAnswerRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L))
                    .thenReturn(List.of(quizAnswer1, quizAnswer2));
            when(answerOptionRepository.findByQuestion_QuestionId(1L))
                    .thenReturn(List.of(optA1, optB1, optC1, optD1));
            when(answerOptionRepository.findByQuestion_QuestionId(2L))
                    .thenReturn(List.of(optA2, optB2));

            // when
            QuizResultResponse response = service.getResult(1L, 1L);

            // then
            assertThat(response.getCorrectAnswers()).isEqualTo(2);
            assertThat(response.getTotalQuestions()).isEqualTo(2);
        }

        // GRES03: All wrong answers
        @Test
        @DisplayName("GRES03 - should return 0 correct when all answers are wrong")
        void getResult_allWrong_returnsZeroCorrect() {
            // given - user answered both incorrectly
            quizAnswer1.setSelectedOption(optC1); // Q1: wrong
            quizAnswer2.setSelectedOption(optB2); // Q2: wrong
            quizResult.setTotalGrade(0.0);

            when(quizResultRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L))
                    .thenReturn(Optional.of(quizResult));
            when(questionRepository.findByQuiz_QuizId(1L)).thenReturn(List.of(q1, q2));
            when(quizAnswerRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L))
                    .thenReturn(List.of(quizAnswer1, quizAnswer2));
            when(answerOptionRepository.findByQuestion_QuestionId(1L))
                    .thenReturn(List.of(optA1, optB1, optC1, optD1));
            when(answerOptionRepository.findByQuestion_QuestionId(2L))
                    .thenReturn(List.of(optA2, optB2));

            // when
            QuizResultResponse response = service.getResult(1L, 1L);

            // then
            assertThat(response.getCorrectAnswers()).isEqualTo(0);
            assertThat(response.getTotalQuestions()).isEqualTo(2);
        }

        // GRES04: Skipped question (no answer submitted)
        @Test
        @DisplayName("GRES04 - should handle skipped question (no QuizAnswer) gracefully")
        void getResult_skippedQuestion_handlesGracefully() {
            // given - only Q1 answer exists, Q2 not answered (skipped)
            when(quizResultRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L))
                    .thenReturn(Optional.of(quizResult));
            when(questionRepository.findByQuiz_QuizId(1L)).thenReturn(List.of(q1, q2));
            when(quizAnswerRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L))
                    .thenReturn(List.of(quizAnswer1)); // only Q1
            when(answerOptionRepository.findByQuestion_QuestionId(1L))
                    .thenReturn(List.of(optA1, optB1, optC1, optD1));
            when(answerOptionRepository.findByQuestion_QuestionId(2L))
                    .thenReturn(List.of(optA2, optB2));

            // when
            QuizResultResponse response = service.getResult(1L, 1L);

            // then
            assertThat(response.getTotalQuestions()).isEqualTo(2);
            assertThat(response.getCorrectAnswers()).isEqualTo(0); // Q1 was wrong, Q2 not in map
        }

        // GRES05: Quiz result not found (abnormal)
        @Test
        @DisplayName("GRES05 - should throw RuntimeException when result not found")
        void getResult_resultNotFound_throwsRuntimeException() {
            // given
            when(quizResultRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L))
                    .thenReturn(Optional.empty());

            // when / then
            assertThatThrownBy(() -> service.getResult(1L, 1L))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("Result not found");
        }

        // GRES06: Quiz has no questions
        @Test
        @DisplayName("GRES06 - should return result with 0 questions when quiz is empty")
        void getResult_noQuestions_returnsEmptyDetails() {
            // given
            quizResult.setTotalGrade(0.0);
            when(quizResultRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L))
                    .thenReturn(Optional.of(quizResult));
            when(questionRepository.findByQuiz_QuizId(1L)).thenReturn(List.of()); // no questions
            when(quizAnswerRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L))
                    .thenReturn(List.of());

            // when
            QuizResultResponse response = service.getResult(1L, 1L);

            // then
            assertThat(response.getTotalQuestions()).isEqualTo(0);
            assertThat(response.getCorrectAnswers()).isEqualTo(0);
            assertThat(response.getDetails()).isEmpty();
        }

        // GRES07: Multiple answers for same question (takes first) (edge case)
        @Test
        @DisplayName("GRES07 - should use first answer when duplicate QuizAnswers exist")
        void getResult_duplicateAnswers_takesFirst() {
            // given - Q1 has 2 QuizAnswers (edge case: duplicate submissions)
            QuizAnswer extraAnswer = new QuizAnswer();
            extraAnswer.setAnswerId(103L);
            extraAnswer.setQuiz(quiz);
            extraAnswer.setQuestion(q1);
            extraAnswer.setUser(user);
            extraAnswer.setSelectedOption(optB1); // correct

            when(quizResultRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L))
                    .thenReturn(Optional.of(quizResult));
            when(questionRepository.findByQuiz_QuizId(1L)).thenReturn(List.of(q1));
            when(quizAnswerRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L))
                    .thenReturn(List.of(quizAnswer1, extraAnswer)); // 2 answers for Q1
            when(answerOptionRepository.findByQuestion_QuestionId(1L))
                    .thenReturn(List.of(optA1, optB1, optC1, optD1));

            // when
            QuizResultResponse response = service.getResult(1L, 1L);

            // then - first answer used (q1Detail selectedOptionId = 1L = optA1 = wrong)
            var q1Detail = response.getDetails().get(0);
            assertThat(q1Detail.getSelectedOptionId()).isEqualTo(1L);
            assertThat(q1Detail.isCorrect()).isFalse();
        }

        // GRES08: No correct option found for question (abnormal)
        @Test
        @DisplayName("GRES08 - should handle question with no correct option gracefully")
        void getResult_noCorrectOption_handlesGracefully() {
            // given - Q2 has no correct option
            when(quizResultRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L))
                    .thenReturn(Optional.of(quizResult));
            when(questionRepository.findByQuiz_QuizId(1L)).thenReturn(List.of(q1, q2));
            when(quizAnswerRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L))
                    .thenReturn(List.of(quizAnswer1, quizAnswer2));
            when(answerOptionRepository.findByQuestion_QuestionId(1L))
                    .thenReturn(List.of(optA1, optB1, optC1, optD1));
            when(answerOptionRepository.findByQuestion_QuestionId(2L))
                    .thenReturn(List.of(optA2, optB2)); // one of them should be correct, but let's say neither

            // Reset correct flags
            optA2.setIsTrue(false);
            optB2.setIsTrue(false);

            // when
            QuizResultResponse response = service.getResult(1L, 1L);

            // then - Q2 should show null correctOptionId
            var q2Detail = response.getDetails().stream()
                    .filter(d -> d.getQuestionId().equals(2L))
                    .findFirst().orElseThrow();
            assertThat(q2Detail.getCorrectOptionId()).isNull();
        }

        // GRES09: Selected option is null (skipped question)
        @Test
        @DisplayName("GRES09 - should handle null selected option gracefully")
        void getResult_nullSelectedOption_handlesGracefully() {
            // given - user skipped Q1
            quizAnswer1.setSelectedOption(null);
            quizResult.setTotalGrade(50.0);

            when(quizResultRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L))
                    .thenReturn(Optional.of(quizResult));
            when(questionRepository.findByQuiz_QuizId(1L)).thenReturn(List.of(q1, q2));
            when(quizAnswerRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L))
                    .thenReturn(List.of(quizAnswer1, quizAnswer2));
            when(answerOptionRepository.findByQuestion_QuestionId(1L))
                    .thenReturn(List.of(optA1, optB1, optC1, optD1));
            when(answerOptionRepository.findByQuestion_QuestionId(2L))
                    .thenReturn(List.of(optA2, optB2));

            // when
            QuizResultResponse response = service.getResult(1L, 1L);

            // then
            var q1Detail = response.getDetails().stream()
                    .filter(d -> d.getQuestionId().equals(1L))
                    .findFirst().orElseThrow();
            assertThat(q1Detail.getSelectedOptionId()).isNull();
            assertThat(q1Detail.getSelectedOptionText()).isNull();
            assertThat(q1Detail.isCorrect()).isFalse();
        }

        // GRES10: Options list returned correctly
        @Test
        @DisplayName("GRES10 - should include all options with correct flag in response")
        void getResult_withOptions_includesAllOptions() {
            // given
            when(quizResultRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L))
                    .thenReturn(Optional.of(quizResult));
            when(questionRepository.findByQuiz_QuizId(1L)).thenReturn(List.of(q1));
            when(quizAnswerRepository.findByQuiz_QuizIdAndUser_Id(1L, 1L))
                    .thenReturn(List.of(quizAnswer1));
            when(answerOptionRepository.findByQuestion_QuestionId(1L))
                    .thenReturn(List.of(optA1, optB1, optC1, optD1));

            // when
            QuizResultResponse response = service.getResult(1L, 1L);

            // then - all 4 options should be included
            var q1Detail = response.getDetails().get(0);
            assertThat(q1Detail.getOptions()).hasSize(4);
            assertThat(q1Detail.getOptions())
                    .anyMatch(o -> o.getOptionId().equals(1L) && !o.isCorrect())
                    .anyMatch(o -> o.getOptionId().equals(2L) && o.isCorrect()); // optB1 is correct
        }
    }
}
