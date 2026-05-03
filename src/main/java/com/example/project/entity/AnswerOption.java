package com.example.project.entity;
import jakarta.persistence.*;
import com.fasterxml.jackson.annotation.JsonIgnore;

@Entity
@Table(name = "Answer_Option")
public class AnswerOption {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "option_id")
    private Long optionId;

    @ManyToOne
    @JoinColumn(name = "question_id")
    @JsonIgnore
    private Question question;

    @Column(name = "name_option")
    private String nameOption;

    @Column(name = "answer")
    private String answer;

    @Column(name = "isTrue")
    private Boolean isTrue;

    public Long getOptionId() { return optionId; }
    public void setOptionId(Long optionId) { this.optionId = optionId; }

    public Question getQuestion() { return question; }
    public void setQuestion(Question question) { this.question = question; }

    public String getNameOption() { return nameOption; }
    public void setNameOption(String nameOption) { this.nameOption = nameOption; }

    public String getAnswer() { return answer; }
    public void setAnswer(String answer) { this.answer = answer; }

    public Boolean getIsTrue() { return isTrue; }
    public void setIsTrue(Boolean isTrue) { this.isTrue = isTrue; }
}