package com.example.project.dto;

import java.util.List;

public class AnswerDetailResponse {
    private Long questionId;
    private String questionTitle;
    private Long selectedOptionId;
    private boolean isCorrect;
    private Long correctOptionId;
    private String correctOptionText;
    private String selectedOptionText;
    private List<OptionItem> options;

    public Long getQuestionId() { return questionId; }
    public void setQuestionId(Long questionId) { this.questionId = questionId; }

    public String getQuestionTitle() { return questionTitle; }
    public void setQuestionTitle(String questionTitle) { this.questionTitle = questionTitle; }

    public Long getSelectedOptionId() { return selectedOptionId; }
    public void setSelectedOptionId(Long selectedOptionId) { this.selectedOptionId = selectedOptionId; }

    public boolean isCorrect() { return isCorrect; }
    public void setCorrect(boolean correct) { isCorrect = correct; }

    public Long getCorrectOptionId() { return correctOptionId; }
    public void setCorrectOptionId(Long id) { this.correctOptionId = id; }

    public String getCorrectOptionText() { return correctOptionText; }
    public void setCorrectOptionText(String t) { this.correctOptionText = t; }

    public String getSelectedOptionText() { return selectedOptionText; }
    public void setSelectedOptionText(String t) { this.selectedOptionText = t; }

    public List<OptionItem> getOptions() { return options; }
    public void setOptions(List<OptionItem> options) { this.options = options; }

    public static class OptionItem {
        private Long optionId;
        private String text;
        private boolean correct;

        public OptionItem(Long optionId, String text, boolean correct) {
            this.optionId = optionId;
            this.text = text;
            this.correct = correct;
        }

        public Long getOptionId() { return optionId; }
        public String getText() { return text; }
        public boolean isCorrect() { return correct; }
    }
}