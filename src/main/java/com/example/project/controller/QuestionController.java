package com.example.project.controller;

import com.example.project.entity.Question;
import com.example.project.entity.Quiz;
import com.example.project.repository.QuestionRepository;
import com.example.project.repository.QuizRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

import java.util.Map;

/**
 * [WHAT] Controller API quản lý các câu hỏi (Questions) trong bài kiểm tra.
 * 
 * [WHY] Cung cấp các endpoint RESTful để tạo mới câu hỏi và truy vấn danh sách câu hỏi 
 * thuộc về một Quiz cụ thể, phục vụ giao diện xây dựng bài thi.
 * 
 * [ANNOTATIONS]
 * - @RestController: Đánh dấu class là REST API controller, tự động serialize kết quả trả về sang JSON.
 * - @RequestMapping("/api/question"): Tiền tố URL cho tài nguyên câu hỏi.
 */
@RestController
@RequestMapping("/api/question")
public class QuestionController {

    @Autowired private QuestionRepository questionRepository;
    @Autowired private QuizRepository quizRepository;

    /**
     * [WHAT] Tạo mới một câu hỏi cho Quiz.
     * 
     * @param body Bản đồ dữ liệu chứa 'quizId' (Long) và 'title' (String) của câu hỏi.
     * @return ResponseEntity chứa đối tượng Question vừa tạo và mã trạng thái 200 OK.
     */
    @PostMapping
    public ResponseEntity<Question> create(@RequestBody Map<String, Object> body) {
        // [STEP 1] Tìm Quiz mẹ dựa trên ID
        Quiz quiz = quizRepository.findById(Long.valueOf(body.get("quizId").toString())).orElseThrow();
        
        // [STEP 2] Thiết lập thông tin và lưu câu hỏi
        Question q = new Question();
        q.setQuiz(quiz);
        q.setTitle(body.get("title").toString());
        
        return ResponseEntity.ok(questionRepository.save(q));
    }

    /**
     * [WHAT] Lấy danh sách câu hỏi theo ID của Quiz.
     * 
     * @param quizId ID của bài kiểm tra cần lấy danh sách câu hỏi.
     * @return ResponseEntity chứa danh sách (List) các Question thuộc về Quiz đó.
     */
    @GetMapping("/quiz/{quizId}")
    public ResponseEntity<List<Question>> getByQuiz(@PathVariable Long quizId) {
        return ResponseEntity.ok(questionRepository.findByQuiz_QuizId(quizId));
    }
}
