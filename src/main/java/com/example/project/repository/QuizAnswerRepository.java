// QuizAnswerRepository.java
package com.example.project.repository;
import com.example.project.entity.QuizAnswer;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface QuizAnswerRepository extends JpaRepository<QuizAnswer, Long> {
    List<QuizAnswer> findByQuiz_QuizIdAndUser_Id(Long quizId, Long uesrId);
    void deleteByQuiz_QuizId(Long quizId);
}   