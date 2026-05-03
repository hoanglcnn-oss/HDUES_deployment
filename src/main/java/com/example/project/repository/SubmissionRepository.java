package com.example.project.repository;

import com.example.project.entity.Submission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface SubmissionRepository extends JpaRepository<Submission, Long> {

    @Query("SELECT COUNT(s) FROM Submission s WHERE s.assignment.assignmentId = :assignmentId")
    long countSubmissionsForAssignment(@Param("assignmentId") Long assignmentId);

    List<Submission> findByAssignment_AssignmentId(Long assignmentId);
    List<Submission> findByAssignment_AssignmentIdAndUser_Id(Long assignmentId, Long userId);
    List<Submission> findByClassRoom_IdAndAssignment_AssignmentId(Long classId, Long assignmentId);
    List<Submission> findByUser_Id(Long userId);
    Optional<Submission> findByAssignment_AssignmentIdAndUser_IdAndClassRoom_Id(Long assignmentId, Long userId, Long classId);
    void deleteByAssignment_Lesson_Id(Long lessonId);

    @Query("SELECT AVG(s.grade) FROM Submission s WHERE s.grade IS NOT NULL")
    Double getGlobalAverageAssignmentGrade();

    @Query("SELECT s.assignment.lesson.subject.code, AVG(s.grade) FROM Submission s WHERE s.grade IS NOT NULL GROUP BY s.assignment.lesson.subject.code")
    List<Object[]> getAverageAssignmentGradeBySubject();

    @Query("SELECT s.grade FROM Submission s WHERE s.grade IS NOT NULL")
    List<Double> getAllGrades();

    @Query("SELECT CAST(s.submittedAt AS date), COUNT(s) FROM Submission s WHERE s.submittedAt >= :startDate GROUP BY CAST(s.submittedAt AS date) ORDER BY CAST(s.submittedAt AS date)")
    List<Object[]> getSubmissionCountLast7Days(@Param("startDate") LocalDateTime startDate);
}
