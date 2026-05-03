package com.example.project.repository;

import com.example.project.entity.Lesson;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface LessonRepository extends JpaRepository<Lesson, Long> {
    List<Lesson> findBySubject_IdOrderByLessonOrderAsc(Long subjectId);
    Optional<Lesson> findTopBySubject_IdOrderByLessonOrderDesc(Long subjectId);
}