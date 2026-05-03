package com.example.project.controller;

import com.example.project.dto.QuizRequest;
import com.example.project.dto.QuizResultResponse;
import com.example.project.dto.SubmitQuizRequest;
import com.example.project.entity.Quiz;
import com.example.project.service.QuizService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * [WHAT] Controller API quản lý vòng đời của bài kiểm tra (Quiz).
 * 
 * [WHY] Tập trung các thao tác CRUD cho Quiz và logic nộp bài/xem kết quả qua giao diện REST, 
 * cho phép tích hợp dễ dàng với các framework frontend hoặc gọi qua AJAX.
 * 
 * [ANNOTATIONS]
 * - @RestController: Xử lý yêu cầu và trả về JSON trực tiếp trong thân phản hồi (HTTP Body).
 * - @RequestMapping("/api/quiz"): Tiền tố cho các API về Quiz.
 */
@RestController
@RequestMapping("/api/quiz")
public class QuizController {

    @Autowired
    private QuizService quizService;

    /**
     * [WHAT] Tạo một bài kiểm tra mới.
     * 
     * @param request DTO chứa thông tin Quiz (tiêu đề, thời lượng, hạn chót).
     * @return ResponseEntity chứa đối tượng Quiz vừa được tạo.
     */
    @PostMapping
    public ResponseEntity<Quiz> create(@RequestBody QuizRequest request) {
        return ResponseEntity.ok(quizService.createQuiz(request));
    }

    /**
     * [WHAT] Lấy danh sách toàn bộ bài kiểm tra.
     * 
     * @return ResponseEntity chứa danh sách các Quiz.
     */
    @GetMapping
    public ResponseEntity<List<Quiz>> getAll() {
        return ResponseEntity.ok(quizService.getAllQuizzes());
    }

    /**
     * [WHAT] Lấy thông tin chi tiết một bài kiểm tra theo ID.
     * 
     * @param id ID của Quiz cần lấy thông tin.
     * @return ResponseEntity chứa đối tượng Quiz tương ứng.
     */
    @GetMapping("/{id}")
    public ResponseEntity<Quiz> getById(@PathVariable Long id) {
        return ResponseEntity.ok(quizService.getQuizById(id));
    }

    /**
     * [WHAT] Cập nhật thông tin bài kiểm tra hiện có.
     * 
     * @param id ID của Quiz cần cập nhật.
     * @param request DTO chứa thông tin mới.
     * @return ResponseEntity chứa đối tượng Quiz sau khi cập nhật.
     */
    @PutMapping("/{id}")
    public ResponseEntity<Quiz> update(@PathVariable Long id, @RequestBody QuizRequest request) {
        return ResponseEntity.ok(quizService.updateQuiz(id, request));
    }

    /**
     * [WHAT] Xóa bài kiểm tra.
     * 
     * @param id ID của Quiz cần xóa.
     * @return ResponseEntity với mã trạng thái 204 No Content nếu xóa thành công.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        quizService.deleteQuiz(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * [WHAT] Xử lý nộp bài kiểm tra.
     * 
     * [WHY] Nhận danh sách câu trả lời từ người dùng, tính toán điểm số thông qua service 
     * và trả về kết quả ngay lập tức để hiển thị trên UI.
     * 
     * @param request DTO chứa các câu trả lời đã chọn.
     * @return ResponseEntity chứa kết quả bài thi (số câu đúng, tổng điểm).
     */
    @PostMapping("/submit")
    public ResponseEntity<QuizResultResponse> submit(@RequestBody SubmitQuizRequest request) {
        return ResponseEntity.ok(quizService.submitQuiz(request));
    }

    /**
     * [WHAT] Truy vấn kết quả bài thi đã thực hiện.
     * 
     * @param quizId ID của bài thi.
     * @param userId ID của người dùng thực hiện bài thi.
     * @return ResponseEntity chứa kết quả chi tiết của lần thi đó.
     */
    @GetMapping("/result/{quizId}/user/{userId}")
    public ResponseEntity<QuizResultResponse> getResult(
            @PathVariable Long quizId,
            @PathVariable Long userId) {
        return ResponseEntity.ok(quizService.getResult(quizId, userId));
    }
    
}
