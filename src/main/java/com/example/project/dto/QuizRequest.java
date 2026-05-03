package com.example.project.dto;
import java.time.LocalDateTime;

public class QuizRequest {
    private String title;
    private Long classId;
    private Long lessonId;
    private LocalDateTime deadline;
    private Integer durationMinutes;

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public Long getClassId() { return classId; }
    public void setClassId(Long classId) { this.classId = classId; }
    public Long getLessonId() { return lessonId; }
    public void setLessonId(Long lessonId) { this.lessonId = lessonId; }
    public LocalDateTime getDeadline() { return deadline; }
    public void setDeadline(LocalDateTime deadline) { this.deadline = deadline; }
    public Integer getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(Integer durationMinutes) { this.durationMinutes = durationMinutes; }
}