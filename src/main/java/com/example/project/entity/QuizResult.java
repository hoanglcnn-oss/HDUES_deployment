package com.example.project.entity;
import jakarta.persistence.*;

@Entity
@Table(name = "Quiz_Result")
public class QuizResult {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "quiz_result_id")
    private Long quizResultId;

    @ManyToOne
    @JoinColumn(name = "quiz_id")
    private Quiz quiz;

    @ManyToOne
    @JoinColumn(name = "class_id")
    private ClassRoom classaRoom;

    @ManyToOne
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "total_grade")
    private Double totalGrade;

    public Long getQuizResultId() { return quizResultId; }
    public void setQuizResultId(Long quizResultId) { this.quizResultId = quizResultId; }

    public Quiz getQuiz() { return quiz; }
    public void setQuiz(Quiz quiz) { this.quiz = quiz; }

    public ClassRoom getClassRoom() { return classaRoom; }
    public void setClassRoom(ClassRoom classaRoom) { this.classaRoom = classaRoom; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public Double getTotalGrade() { return totalGrade; }
    public void setTotalGrade(Double totalGrade) { this.totalGrade = totalGrade; }
}