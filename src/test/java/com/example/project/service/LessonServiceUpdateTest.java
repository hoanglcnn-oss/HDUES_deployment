package com.example.project.service;

import com.example.project.entity.Lesson;
import com.example.project.entity.Subject;
import com.example.project.repository.AssignmentRepository;
import com.example.project.repository.LessonRepository;
import com.example.project.repository.MaterialRepository;
import com.example.project.repository.QuizRepository;
import com.example.project.repository.SubmissionRepository;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for LessonService.updateLesson()
 * Covers: LUP01–LUP13
 */
@ExtendWith(MockitoExtension.class)
class LessonServiceUpdateTest {

    @Mock
    private LessonRepository lessonRepository;
    @Mock
    private QuizRepository quizRepository;
    @Mock
    private QuizService quizService;
    @Mock
    private MaterialRepository materialRepository;
    @Mock
    private AssignmentRepository assignmentRepository;
    @Mock
    private SubmissionRepository submissionRepository;

    @InjectMocks
    private LessonService service;

    private Lesson existingLesson;

    @BeforeEach
    void setUp() {
        existingLesson = new Lesson();
        existingLesson.setId(1L);
        existingLesson.setTitle("Lesson 1");
        existingLesson.setDescription("Description 1");
        existingLesson.setLessonOrder(1);
        existingLesson.setStatus(true);
        existingLesson.setOverviewVideoUrl("https://www.youtube.com/watch?v=abc123");
    }

    // ========================================================================
    // updateLesson Tests (LUP01–LUP13)
    // ========================================================================

    @Nested
    @DisplayName("updateLesson")
    class UpdateLessonTests {

        // LUP01: Normal - Update all fields successfully
        @Test
        @DisplayName("LUP01 - should update all fields when all parameters are provided")
        void updateLesson_allFieldsProvided_updatesAll() {
            // given
            when(lessonRepository.findById(1L)).thenReturn(Optional.of(existingLesson));
            when(lessonRepository.save(any(Lesson.class))).thenAnswer(inv -> inv.getArgument(0));

            // when
            Lesson result = service.updateLesson(
                    1L,
                    "New Title",
                    "New Description",
                    5,
                    false,
                    "https://youtu.be/xyz789"
            );

            // then
            assertThat(result.getTitle()).isEqualTo("New Title");
            assertThat(result.getDescription()).isEqualTo("New Description");
            assertThat(result.getLessonOrder()).isEqualTo(5);
            assertThat(result.getStatus()).isFalse();
            assertThat(result.getOverviewVideoUrl()).isEqualTo("https://youtu.be/xyz789");
        }

        // LUP02: Normal - Update only title
        @Test
        @DisplayName("LUP02 - should update only title when other params are null")
        void updateLesson_onlyTitle_updatesTitle() {
            // given
            when(lessonRepository.findById(1L)).thenReturn(Optional.of(existingLesson));
            when(lessonRepository.save(any(Lesson.class))).thenAnswer(inv -> inv.getArgument(0));

            // when
            Lesson result = service.updateLesson(1L, "Updated Title", null, null, null, null);

            // then
            assertThat(result.getTitle()).isEqualTo("Updated Title");
            assertThat(result.getDescription()).isEqualTo("Description 1"); // unchanged
            assertThat(result.getLessonOrder()).isEqualTo(1); // unchanged
            assertThat(result.getStatus()).isTrue(); // unchanged
        }

        // LUP03: Normal - Update only description
        @Test
        @DisplayName("LUP03 - should update only description")
        void updateLesson_onlyDescription_updatesDescription() {
            // given
            when(lessonRepository.findById(1L)).thenReturn(Optional.of(existingLesson));
            when(lessonRepository.save(any(Lesson.class))).thenAnswer(inv -> inv.getArgument(0));

            // when
            Lesson result = service.updateLesson(1L, null, "Updated Description", null, null, null);

            // then
            assertThat(result.getTitle()).isEqualTo("Lesson 1"); // unchanged
            assertThat(result.getDescription()).isEqualTo("Updated Description");
        }

        // LUP04: Normal - Update only lessonOrder
        @Test
        @DisplayName("LUP04 - should update only lessonOrder")
        void updateLesson_onlyLessonOrder_updatesLessonOrder() {
            // given
            when(lessonRepository.findById(1L)).thenReturn(Optional.of(existingLesson));
            when(lessonRepository.save(any(Lesson.class))).thenAnswer(inv -> inv.getArgument(0));

            // when
            Lesson result = service.updateLesson(1L, null, null, 10, null, null);

            // then
            assertThat(result.getLessonOrder()).isEqualTo(10);
        }

        // LUP05: Normal - Update only status
        @Test
        @DisplayName("LUP05 - should update only status")
        void updateLesson_onlyStatus_updatesStatus() {
            // given
            when(lessonRepository.findById(1L)).thenReturn(Optional.of(existingLesson));
            when(lessonRepository.save(any(Lesson.class))).thenAnswer(inv -> inv.getArgument(0));

            // when
            Lesson result = service.updateLesson(1L, null, null, null, false, null);

            // then
            assertThat(result.getStatus()).isFalse();
        }

        // LUP06: Normal - Update only overviewVideoUrl with valid YouTube URL
        @Test
        @DisplayName("LUP06 - should update overviewVideoUrl with valid YouTube URL")
        void updateLesson_validYouTubeUrl_updatesUrl() {
            // given
            when(lessonRepository.findById(1L)).thenReturn(Optional.of(existingLesson));
            when(lessonRepository.save(any(Lesson.class))).thenAnswer(inv -> inv.getArgument(0));

            // when
            Lesson result = service.updateLesson(1L, null, null, null, null, "https://youtu.be/new123");

            // then
            assertThat(result.getOverviewVideoUrl()).isEqualTo("https://youtu.be/new123");
        }

        // LUP07: Normal - Update overviewVideoUrl to null (removes URL)
        @Test
        @DisplayName("LUP07 - should set overviewVideoUrl to null when null is provided")
        void updateLesson_nullVideoUrl_setsNull() {
            // given
            when(lessonRepository.findById(1L)).thenReturn(Optional.of(existingLesson));
            when(lessonRepository.save(any(Lesson.class))).thenAnswer(inv -> inv.getArgument(0));

            // when
            Lesson result = service.updateLesson(1L, null, null, null, null, null);

            // then
            assertThat(result.getOverviewVideoUrl()).isNull();
        }

        // LUP08: Normal - Blank title is ignored (existing title kept)
        @Test
        @DisplayName("LUP08 - should keep existing title when blank title is provided")
        void updateLesson_blankTitle_keepsExisting() {
            // given
            when(lessonRepository.findById(1L)).thenReturn(Optional.of(existingLesson));
            when(lessonRepository.save(any(Lesson.class))).thenAnswer(inv -> inv.getArgument(0));

            // when
            Lesson result = service.updateLesson(1L, "   ", null, null, null, null);

            // then
            assertThat(result.getTitle()).isEqualTo("Lesson 1"); // unchanged
        }

        // LUP09: Abnormal - id is null → NullPointerException
        @Test
        @DisplayName("LUP09 - should throw NullPointerException when id is null")
        void updateLesson_nullId_throwsNullPointerException() {
            // when / then
            assertThatThrownBy(() -> service.updateLesson(null, "Title", null, null, null, null))
                    .isInstanceOf(NullPointerException.class);
        }

        // LUP10: Abnormal - Lesson not found
        @Test
        @DisplayName("LUP10 - should throw IllegalArgumentException when lesson not found")
        void updateLesson_lessonNotFound_throwsException() {
            // given
            when(lessonRepository.findById(999L)).thenReturn(Optional.empty());

            // when / then
            assertThatThrownBy(() -> service.updateLesson(999L, "Title", null, null, null, null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Invalid lesson Id: 999");
        }

        // LUP11: Abnormal - Invalid overviewVideoUrl (non-YouTube)
        @Test
        @DisplayName("LUP11 - should throw IllegalArgumentException for invalid video URL")
        void updateLesson_invalidVideoUrl_throwsException() {
            // given
            when(lessonRepository.findById(1L)).thenReturn(Optional.of(existingLesson));

            // when / then
            assertThatThrownBy(() -> service.updateLesson(1L, null, null, null, null, "https://vimeo.com/video123"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Only YouTube links are allowed");
        }

        // LUP12: Abnormal - Invalid overviewVideoUrl format
        @Test
        @DisplayName("LUP12 - should throw IllegalArgumentException for malformed URL")
        void updateLesson_malformedUrl_throwsException() {
            // given
            when(lessonRepository.findById(1L)).thenReturn(Optional.of(existingLesson));

            // when / then
            assertThatThrownBy(() -> service.updateLesson(1L, null, null, null, null, "not a valid url"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Invalid URL format");
        }

        // LUP13: Normal - YouTube URL with different formats
        @Test
        @DisplayName("LUP13 - should accept various YouTube URL formats")
        void updateLesson_variousYouTubeFormats_succeeds() {
            // given
            when(lessonRepository.findById(1L)).thenReturn(Optional.of(existingLesson));
            when(lessonRepository.save(any(Lesson.class))).thenAnswer(inv -> inv.getArgument(0));

            String[] validUrls = {
                    "https://www.youtube.com/watch?v=abc123",
                    "https://youtu.be/abc123",
                    "https://www.youtube.com/embed/abc123",
                    "https://www.youtube.com/shorts/abc123",
                    "  https://youtu.be/abc123  " // with spaces
            };

            for (String url : validUrls) {
                // when
                Lesson result = service.updateLesson(1L, null, null, null, null, url);
                // then
                assertThat(result.getOverviewVideoUrl()).isNotNull();
            }
        }

        // LUP14: Normal - Trims spaces from title
        @Test
        @DisplayName("LUP14 - should trim spaces from title")
        void updateLesson_titleWithSpaces_trimsAndUpdates() {
            // given
            when(lessonRepository.findById(1L)).thenReturn(Optional.of(existingLesson));
            when(lessonRepository.save(any(Lesson.class))).thenAnswer(inv -> inv.getArgument(0));

            // when
            Lesson result = service.updateLesson(1L, "  New Title  ", null, null, null, null);

            // then
            assertThat(result.getTitle()).isEqualTo("New Title");
        }

        // LUP15: Normal - Update all nulls (keeps existing values)
        @Test
        @DisplayName("LUP15 - should keep existing values when all params are null")
        void updateLesson_allNulls_keepsExisting() {
            // given
            when(lessonRepository.findById(1L)).thenReturn(Optional.of(existingLesson));
            when(lessonRepository.save(any(Lesson.class))).thenAnswer(inv -> inv.getArgument(0));

            // when
            Lesson result = service.updateLesson(1L, null, null, null, null, null);

            // then
            assertThat(result.getTitle()).isEqualTo("Lesson 1");
            assertThat(result.getDescription()).isEqualTo("Description 1");
            assertThat(result.getLessonOrder()).isEqualTo(1);
            assertThat(result.getStatus()).isTrue();
            assertThat(result.getOverviewVideoUrl()).isEqualTo("https://www.youtube.com/watch?v=abc123");
        }
    }
}
