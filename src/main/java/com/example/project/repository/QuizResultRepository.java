// QuizResultRepository.java
package com.example.project.repository;
import com.example.project.entity.QuizResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;

public interface QuizResultRepository extends JpaRepository<QuizResult, Long> {
    List<QuizResult> findByQuiz_QuizId(Long quizId);
    Optional<QuizResult> findByQuiz_QuizIdAndUser_Id(Long quizId, Long userId);
    List<QuizResult> findByUser_Id(Long userId);
    boolean existsByQuiz_QuizId(Long quizId);
    void deleteByQuiz_QuizId(Long quizId);

    @Query("SELECT AVG(qr.totalGrade) FROM QuizResult qr")
    Double getGlobalAverageQuizScore();

    @Query("SELECT s.code, AVG(qr.totalGrade) FROM QuizResult qr JOIN qr.quiz q JOIN q.lesson l JOIN l.subject s GROUP BY s.code")
    List<Object[]> getAverageQuizScoreBySubject();

    @Query("SELECT qr.totalGrade FROM QuizResult qr")
    List<Double> getAllGrades();
}