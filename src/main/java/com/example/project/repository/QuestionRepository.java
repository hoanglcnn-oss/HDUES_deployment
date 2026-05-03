package com.example.project.repository;
import com.example.project.entity.Question;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;


public interface QuestionRepository extends JpaRepository<Question, Long> {
    List<Question> findByQuiz_QuizId(Long quizId);
    List<Question> findByQuiz_QuizIdOrderByQuestionIdAsc(Long quizId);
    void deleteByQuiz_QuizId(Long quizId);
}