// AnswerOptionRepository.java
package com.example.project.repository;
import com.example.project.entity.AnswerOption;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AnswerOptionRepository extends JpaRepository<AnswerOption, Long> {
    List<AnswerOption> findByQuestion_QuestionId(Long questionId);
    void deleteByQuestion_QuestionId(Long questionId);
}