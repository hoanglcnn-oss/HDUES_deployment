package com.example.project.repository;

import com.example.project.entity.Material;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MaterialRepository extends JpaRepository<Material, Long> {
    List<Material> findByLesson_Id(Long lessonId);
    void deleteByLesson_Id(Long lessonId);
    List<Material> findByLesson_IdAndClassRoom_Id(Long lessonId, Long classId);
    List<Material> findByLesson_Subject_IdAndClassRoom_Id(Long subjectId, Long classId);

    @Query("""
            SELECT m
            FROM Material m
            WHERE m.lesson.id = :lessonId
              AND (m.classRoom IS NULL OR m.classRoom.id = :classId)
            """)
    List<Material> findAccessibleByLessonIdAndClassId(@Param("lessonId") Long lessonId, @Param("classId") Long classId);

    @Query("""
            SELECT m
            FROM Material m
            WHERE m.lesson.subject.id = :subjectId
              AND (m.classRoom IS NULL OR m.classRoom.id = :classId)
            """)
    List<Material> findAccessibleBySubjectIdAndClassId(@Param("subjectId") Long subjectId, @Param("classId") Long classId);
}