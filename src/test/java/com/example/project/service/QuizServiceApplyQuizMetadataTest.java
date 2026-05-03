package com.example.project.service;

import com.example.project.dto.QuizRequest;
import com.example.project.entity.*;
import com.example.project.repository.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for QuizService.
 * Covers: createQuiz / applyQuizMetadata (CQM01–CQM14)
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class QuizServiceApplyQuizMetadataTest {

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
    private ClassRoom classRoom;
    private Subject subject;
    private Lesson lesson;

    @BeforeEach
    void setUp() {
        // Setup Subject
        subject = new Subject();
        subject.setId(1L);
        subject.setCode("MATH");
        subject.setName("Mathematics");

        // Setup ClassRoom
        classRoom = new ClassRoom();
        classRoom.setId(1L);
        classRoom.setCode("CLS01");
        classRoom.setSubjects(List.of(subject));

        // Setup Lesson
        lesson = new Lesson();
        lesson.setId(1L);
        lesson.setTitle("Lesson 1");
        lesson.setSubject(subject);
    }

    // ========================================================================
    // createQuiz / applyQuizMetadata Tests (CQM01–CQM14)
    // ========================================================================

    @Nested
    @DisplayName("createQuiz / applyQuizMetadata")
    class CreateQuizTests {

        // CQM01: Valid request with all fields (normal)
        @Test
        @DisplayName("CQM01 - should create quiz with valid request and all fields")
        void createQuiz_validRequest_createsQuiz() {
            // given
            QuizRequest request = new QuizRequest();
            request.setTitle("Quiz 1");
            request.setClassId(1L);
            request.setLessonId(1L);
            request.setDeadline(LocalDateTime.now().plusDays(7));
            request.setDurationMinutes(60);

            when(classRoomRepository.findById(1L)).thenReturn(Optional.of(classRoom));
            when(lessonRepository.findById(1L)).thenReturn(Optional.of(lesson));
            when(quizRepository.save(any(Quiz.class))).thenAnswer(inv -> {
                Quiz q = inv.getArgument(0);
                q.setQuizId(1L);
                return q;
            });

            // when
            Quiz result = service.createQuiz(request);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getTitle()).isEqualTo("Quiz 1");
            assertThat(result.getClassRoom()).isEqualTo(classRoom);
            assertThat(result.getLesson()).isEqualTo(lesson);
            assertThat(result.getDeadline()).isNotNull();
            assertThat(result.getDurationMinutes()).isEqualTo(60);
        }

        // CQM02: Valid request without optional fields (deadline, duration)
        @Test
        @DisplayName("CQM02 - should create quiz without deadline and duration")
        void createQuiz_noOptionalFields_createsQuiz() {
            // given
            QuizRequest request = new QuizRequest();
            request.setTitle("Quiz 2");
            request.setClassId(1L);
            request.setLessonId(1L);
            // deadline = null, duration = null

            when(classRoomRepository.findById(1L)).thenReturn(Optional.of(classRoom));
            when(lessonRepository.findById(1L)).thenReturn(Optional.of(lesson));
            when(quizRepository.save(any(Quiz.class))).thenAnswer(inv -> {
                Quiz q = inv.getArgument(0);
                q.setQuizId(1L);
                return q;
            });

            // when
            Quiz result = service.createQuiz(request);

            // then
            assertThat(result.getDeadline()).isNull();
            assertThat(result.getDurationMinutes()).isNull();
        }

        // CQM03: null classId (abnormal)
        @Test
        @DisplayName("CQM03 - should throw IllegalArgumentException when classId is null")
        void createQuiz_nullClassId_throwsIllegalArgumentException() {
            // given
            QuizRequest request = new QuizRequest();
            request.setTitle("Quiz 3");
            request.setClassId(null);
            request.setLessonId(1L);

            // when / then
            assertThatThrownBy(() -> service.createQuiz(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Class is required");
        }

        // CQM04: null lessonId (abnormal)
        @Test
        @DisplayName("CQM04 - should throw IllegalArgumentException when lessonId is null")
        void createQuiz_nullLessonId_throwsIllegalArgumentException() {
            // given
            QuizRequest request = new QuizRequest();
            request.setTitle("Quiz 4");
            request.setClassId(1L);
            request.setLessonId(null);

            // when / then
            assertThatThrownBy(() -> service.createQuiz(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Lesson is required");
        }

        // CQM05: Class not found (abnormal)
        @Test
        @DisplayName("CQM05 - should throw IllegalArgumentException when class not found")
        void createQuiz_classNotFound_throwsIllegalArgumentException() {
            // given
            QuizRequest request = new QuizRequest();
            request.setTitle("Quiz 5");
            request.setClassId(999L);
            request.setLessonId(1L);

            when(classRoomRepository.findById(999L)).thenReturn(Optional.empty());

            // when / then
            assertThatThrownBy(() -> service.createQuiz(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Class not found");
        }

        // CQM06: Lesson not found (abnormal)
        @Test
        @DisplayName("CQM06 - should throw IllegalArgumentException when lesson not found")
        void createQuiz_lessonNotFound_throwsIllegalArgumentException() {
            // given
            QuizRequest request = new QuizRequest();
            request.setTitle("Quiz 6");
            request.setClassId(1L);
            request.setLessonId(999L);

            when(classRoomRepository.findById(1L)).thenReturn(Optional.of(classRoom));
            when(lessonRepository.findById(999L)).thenReturn(Optional.empty());

            // when / then
            assertThatThrownBy(() -> service.createQuiz(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Lesson not found");
        }

        // CQM07: Lesson does not belong to class (abnormal)
        @Test
        @DisplayName("CQM07 - should throw IllegalArgumentException when lesson belongs to different subject")
        void createQuiz_lessonNotInClass_throwsIllegalArgumentException() {
            // given - lesson belongs to different subject
            Subject otherSubject = new Subject();
            otherSubject.setId(999L);
            otherSubject.setCode("OTHER");

            Lesson otherLesson = new Lesson();
            otherLesson.setId(2L);
            otherLesson.setTitle("Other Lesson");
            otherLesson.setSubject(otherSubject);

            QuizRequest request = new QuizRequest();
            request.setTitle("Quiz 7");
            request.setClassId(1L);
            request.setLessonId(2L);

            when(classRoomRepository.findById(1L)).thenReturn(Optional.of(classRoom));
            when(lessonRepository.findById(2L)).thenReturn(Optional.of(otherLesson));

            // when / then
            assertThatThrownBy(() -> service.createQuiz(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("does not belong to the selected class");
        }

        // CQM08: Deadline in the past (abnormal)
        @Test
        @DisplayName("CQM08 - should throw IllegalArgumentException when deadline is in the past")
        void createQuiz_pastDeadline_throwsIllegalArgumentException() {
            // given
            QuizRequest request = new QuizRequest();
            request.setTitle("Quiz 8");
            request.setClassId(1L);
            request.setLessonId(1L);
            request.setDeadline(LocalDateTime.now().minusDays(1)); // past

            // when / then
            assertThatThrownBy(() -> service.createQuiz(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Deadline must be in the future");
        }

        // CQM09: Deadline exactly now (boundary - should fail as it's not in future)
        // Note: Validation order in applyQuizMetadata is: classId null check → class lookup →
        // lessonId null check → lesson lookup → deadline check. So class must be found first.
        @Test
        @DisplayName("CQM09 - should throw IllegalArgumentException when deadline is now (not in future)")
        void createQuiz_deadlineNow_throwsIllegalArgumentException() {
            // given
            QuizRequest request = new QuizRequest();
            request.setTitle("Quiz 9");
            request.setClassId(1L);
            request.setLessonId(1L);
            request.setDeadline(LocalDateTime.now()); // exactly now

            when(classRoomRepository.findById(1L)).thenReturn(Optional.of(classRoom));
            when(lessonRepository.findById(1L)).thenReturn(Optional.of(lesson));

            // when / then - deadline is not in future, so should throw
            assertThatThrownBy(() -> service.createQuiz(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Deadline must be in the future");
        }

        // CQM10: Duration less than 1 minute (abnormal)
        @Test
        @DisplayName("CQM10 - should throw IllegalArgumentException when duration is 0")
        void createQuiz_zeroDuration_throwsIllegalArgumentException() {
            // given
            QuizRequest request = new QuizRequest();
            request.setTitle("Quiz 10");
            request.setClassId(1L);
            request.setLessonId(1L);
            request.setDurationMinutes(0);

            // when / then
            assertThatThrownBy(() -> service.createQuiz(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("at least 1 minute");
        }

        // CQM11: Negative duration (abnormal)
        @Test
        @DisplayName("CQM11 - should throw IllegalArgumentException when duration is negative")
        void createQuiz_negativeDuration_throwsIllegalArgumentException() {
            // given
            QuizRequest request = new QuizRequest();
            request.setTitle("Quiz 11");
            request.setClassId(1L);
            request.setLessonId(1L);
            request.setDurationMinutes(-5);

            // when / then
            assertThatThrownBy(() -> service.createQuiz(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("at least 1 minute");
        }

        // CQM12: Class with null subjects (abnormal)
        @Test
        @DisplayName("CQM12 - should throw IllegalArgumentException when class has no subjects")
        void createQuiz_classWithNullSubjects_throwsIllegalArgumentException() {
            // given
            classRoom.setSubjects(null);

            QuizRequest request = new QuizRequest();
            request.setTitle("Quiz 12");
            request.setClassId(1L);
            request.setLessonId(1L);

            when(classRoomRepository.findById(1L)).thenReturn(Optional.of(classRoom));
            when(lessonRepository.findById(1L)).thenReturn(Optional.of(lesson));

            // when / then
            assertThatThrownBy(() -> service.createQuiz(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("does not belong to the selected class");
        }

        // CQM13: Lesson with null subject (abnormal)
        @Test
        @DisplayName("CQM13 - should throw IllegalArgumentException when lesson has no subject")
        void createQuiz_lessonWithNullSubject_throwsIllegalArgumentException() {
            // given
            lesson.setSubject(null);

            QuizRequest request = new QuizRequest();
            request.setTitle("Quiz 13");
            request.setClassId(1L);
            request.setLessonId(1L);

            when(classRoomRepository.findById(1L)).thenReturn(Optional.of(classRoom));
            when(lessonRepository.findById(1L)).thenReturn(Optional.of(lesson));

            // when / then
            assertThatThrownBy(() -> service.createQuiz(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("does not belong to the selected class");
        }

        // CQM14: Class with empty subjects list
        @Test
        @DisplayName("CQM14 - should throw IllegalArgumentException when class has empty subjects list")
        void createQuiz_classWithEmptySubjects_throwsIllegalArgumentException() {
            // given
            classRoom.setSubjects(List.of());

            QuizRequest request = new QuizRequest();
            request.setTitle("Quiz 14");
            request.setClassId(1L);
            request.setLessonId(1L);

            when(classRoomRepository.findById(1L)).thenReturn(Optional.of(classRoom));
            when(lessonRepository.findById(1L)).thenReturn(Optional.of(lesson));

            // when / then
            assertThatThrownBy(() -> service.createQuiz(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("does not belong to the selected class");
        }
    }
}
