package com.example.project.repository;

import com.example.project.entity.Assignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface AssignmentRepository extends JpaRepository<Assignment, Long> {
    List<Assignment> findByLesson_Id(Long lessonId);
    void deleteByLesson_Id(Long lessonId);
    List<Assignment> findByLesson_IdOrderByDeadlineAsc(Long lessonId);
    List<Assignment> findByLesson_IdAndClassRoom_Id(Long lessonId, Long classId);
    List<Assignment> findByLesson_IdAndClassRoom_IdOrderByDeadlineAsc(Long lessonId, Long classId);
    List<Assignment> findByLesson_Subject_IdAndClassRoom_Id(Long subjectId, Long classId);
    List<Assignment> findByQuiz_QuizId(Long quizId);
    /**
     * Per-class scope only: rows with {@code class_room_id} NULL must not appear on every class
     * sharing the same lesson (lessons are subject-scoped, not class-scoped).
     */
    @Query("""
            SELECT a
            FROM Assignment a
            WHERE a.lesson.id = :lessonId
              AND a.classRoom.id = :classId
            ORDER BY a.deadline ASC
            """)
    List<Assignment> findAccessibleByLessonIdAndClassIdOrderByDeadline(@Param("lessonId") Long lessonId, @Param("classId") Long classId);

    @Query("SELECT a FROM Assignment a WHERE a.classRoom.id = :classId AND a.lesson.subject.id = :subjectId AND a.deadline > :now ORDER BY a.deadline ASC")
    List<Assignment> findUpcomingByClassIdAndSubjectIdOrderByDeadline(@Param("classId") Long classId, @Param("subjectId") Long subjectId, @Param("now") LocalDateTime now);
}
