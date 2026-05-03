package com.example.project.controller;

import com.example.project.entity.AnswerOption;
import com.example.project.entity.Question;
import com.example.project.repository.AnswerOptionRepository;
import com.example.project.repository.QuestionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

import java.util.Map;

/**
 * [WHAT] Controller API quản lý các tùy chọn câu trả lời (Answer Options).
 * 
 * [WHY] Cung cấp các endpoint RESTful để tạo mới và truy vấn danh sách tùy chọn cho từng câu hỏi, 
 * hỗ trợ việc xây dựng và quản lý nội dung bài kiểm tra (Quiz) một cách linh hoạt.
 * 
 * [ANNOTATIONS]
 * - @RestController: Kết hợp @Controller và @ResponseBody, trả về dữ liệu trực tiếp dưới dạng JSON thay vì View.
 * - @RequestMapping("/api/answer-option"): Tiền tố URL cho các API liên quan đến tùy chọn câu trả lời.
 */
@RestController
@RequestMapping("/api/answer-option")
public class AnswerOptionController {

    @Autowired private AnswerOptionRepository answerOptionRepository;
    @Autowired private QuestionRepository questionRepository;

    /**
     * [WHAT] Tạo mới một tùy chọn câu trả lời cho một câu hỏi cụ thể.
     * 
     * [WHY] Cho phép lưu trữ nội dung đáp án, xác định đáp án đúng/sai và liên kết trực tiếp với câu hỏi mẹ.
     * 
     * @param body Bản đồ chứa thông tin: questionId, nameOption, answer, và isTrue.
     * @return ResponseEntity chứa đối tượng AnswerOption đã được lưu thành công và mã HTTP 200 OK.
     */
    @PostMapping
    public ResponseEntity<AnswerOption> create(@RequestBody Map<String, Object> body) {
        // [STEP 1] Tìm thực thể Question mẹ dựa trên ID truyền vào từ body
        Question q = questionRepository.findById(Long.valueOf(body.get("questionId").toString())).orElseThrow();

        // [STEP 2] Khởi tạo và gán giá trị cho AnswerOption mới
        AnswerOption opt = new AnswerOption();
        opt.setQuestion(q);
        opt.setNameOption(body.get("nameOption").toString());
        opt.setAnswer(body.get("answer").toString());
        opt.setIsTrue((Boolean) body.get("isTrue"));

        // [STEP 3] Lưu xuống database và trả về kết quả
        return ResponseEntity.ok(answerOptionRepository.save(opt));
    }

    /**
     * [WHAT] Lấy danh sách tất cả các tùy chọn câu trả lời thuộc về một câu hỏi.
     * 
     * [WHY] Hỗ trợ hiển thị nội dung câu hỏi đầy đủ các lựa chọn trên giao diện làm bài hoặc chỉnh sửa quiz.
     * 
     * @param questionId ID của câu hỏi cần lấy tùy chọn.
     * @return ResponseEntity chứa danh sách các AnswerOption tương ứng.
     */
    @GetMapping("/question/{questionId}")
    public ResponseEntity<List<AnswerOption>> getByQuestion(@PathVariable Long questionId) {
        // Truy vấn trực tiếp từ repository dựa trên ID câu hỏi
        return ResponseEntity.ok(answerOptionRepository.findByQuestion_QuestionId(questionId));
    }
}
