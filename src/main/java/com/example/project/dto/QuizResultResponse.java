// QuizResultResponse.java
package com.example.project.dto;
import java.util.List;

public class QuizResultResponse {
    private Long quizResultId;
    private Double totalGrade;
    private int totalQuestions;
    private int correctAnswers;
    private List<AnswerDetailResponse> details;

    public Long getQuizResultId() { return quizResultId; }
    public void setQuizResultId(Long quizResultId) { this.quizResultId = quizResultId; }

    public Double getTotalGrade() { return totalGrade; }
    public void setTotalGrade(Double totalGrade) { this.totalGrade = totalGrade; }

    public int getTotalQuestions() { return totalQuestions; }
    public void setTotalQuestions(int totalQuestions) { this.totalQuestions = totalQuestions; }

    public int getCorrectAnswers() { return correctAnswers; }
    public void setCorrectAnswers(int correctAnswers) { this.correctAnswers = correctAnswers; }

    public List<AnswerDetailResponse> getDetails() { return details; }
    public void setDetails(List<AnswerDetailResponse> details) { this.details = details; }
}