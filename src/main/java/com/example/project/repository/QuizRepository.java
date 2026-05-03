package com.example.project.repository;

import com.example.project.entity.Quiz;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface QuizRepository extends JpaRepository<Quiz, Long> {
    List<Quiz> findByLesson_Subject_Id(Long subjectId);
    List<Quiz> findByLesson_IdAndClassRoom_Id(Long lessonId, Long classId);
    List<Quiz> findByLesson_Id(Long lessonId);

    @Query("""
            SELECT q
            FROM Quiz q
            WHERE q.lesson.id = :lessonId
              AND q.classRoom.id = :classRoomId
            """)
    List<Quiz> findAccessibleByLessonIdAndClassId(@Param("lessonId") Long lessonId, @Param("classRoomId") Long classRoomId);

    // Legacy query used by QuizViewController
    List<Quiz> findByClassRoom_Id(Long classId);
    List<Quiz> findByClassRoom_IdIn(List<Long> classIds);

    boolean existsByLesson_Id(Long lessonId);
}