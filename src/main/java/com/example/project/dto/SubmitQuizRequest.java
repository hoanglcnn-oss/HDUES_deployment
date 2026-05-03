// SubmitQuizRequest.java
package com.example.project.dto;
import java.util.Map;

public class SubmitQuizRequest {
    private Long quizId;
    private Long userId;
    private Long classId;
    // key: questionId, value: optionId được chọn
    private Map<Long, Long> answers;

    public Long getQuizId() { return quizId; }
    public void setQuizId(Long quizId) { this.quizId = quizId; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public Long getClassId() { return classId; }
    public void setClassId(Long classId) { this.classId = classId; }

    public Map<Long, Long> getAnswers() { return answers; }
    public void setAnswers(Map<Long, Long> answers) { this.answers = answers; }
}