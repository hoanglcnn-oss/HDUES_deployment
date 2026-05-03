package com.example.project.controller;

import com.example.project.entity.ClassRoom;
import com.example.project.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * [WHAT] Controller xử lý dữ liệu và hiển thị trang Dashboard cho bộ phận đào tạo (Training Department).
 * 
 * [WHY] Tổng hợp các chỉ số quan trọng (Key Metrics) và dữ liệu thống kê từ nhiều nguồn 
 * (Student, Class, Quiz, Assignment) để cung cấp cái nhìn trực quan về hiệu quả đào tạo qua biểu đồ.
 * 
 * [ANNOTATIONS]
 * - @Controller: Xử lý request web và trả về giao diện Dashboard.
 * - @RequestMapping("/training"): Tiền tố cho các tính năng thuộc phân hệ quản lý đào tạo.
 * - @RequiredArgsConstructor: Hỗ trợ Dependency Injection cho các Repository cần thiết thông qua constructor.
 */
@Controller
@RequestMapping("/training")
@RequiredArgsConstructor
public class DashboardController {
    private final SubjectRepository subjectRepository;
    private final ClassRoomRepository classRoomRepository;
    private final UserRepository userRepository;
    private final QuizResultRepository quizResultRepository;
    private final SubmissionRepository submissionRepository;

    /**
     * [WHAT] Thu thập dữ liệu thống kê và hiển thị trang Dashboard chính.
     * 
     * [WHY] Thực hiện các truy vấn đếm, tính trung bình điểm và xử lý dữ liệu biểu đồ (Grade Distribution, 
     * Submission Trend) theo thời gian để phục vụ báo cáo quản trị.
     * 
     * @param model Đối tượng chứa toàn bộ dữ liệu thống kê (metrics, chart labels, values) để hiển thị lên UI.
     * @return Tên template "training/dashboard" kèm theo toàn bộ dữ liệu thống kê đã xử lý.
     */
    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        // [STEP 1] Thu thập các chỉ số cơ bản (Key Metrics)
        long totalStudents = userRepository.countActiveStudents();
        long totalClasses = classRoomRepository.countByStatusTrue();
        Double avgQuiz = quizResultRepository.getGlobalAverageQuizScore();
        Double avgAssignment = submissionRepository.getGlobalAverageAssignmentGrade();

        model.addAttribute("totalStudents", totalStudents);
        model.addAttribute("totalClasses", totalClasses);
        model.addAttribute("avgQuizScore", avgQuiz != null ? Math.round(avgQuiz * 100.0) / 100.0 : 0.0);
        model.addAttribute("avgAssignmentGrade", avgAssignment != null ? Math.round(avgAssignment * 100.0) / 100.0 : 0.0);

        // [STEP 2] Xử lý dữ liệu biểu đồ: Điểm trung bình theo môn học
        List<Object[]> quizBySub = quizResultRepository.getAverageQuizScoreBySubject();
        List<Object[]> assignBySub = submissionRepository.getAverageAssignmentGradeBySubject();

        Map<String, Map<String, Double>> subjectData = new HashMap<>();
        for (Object[] row : quizBySub) {
            String code = (String) row[0];
            Double val = (Double) row[1];
            subjectData.computeIfAbsent(code, k -> new HashMap<>()).put("quiz", val);
        }
        for (Object[] row : assignBySub) {
            String code = (String) row[0];
            Double val = (Double) row[1];
            subjectData.computeIfAbsent(code, k -> new HashMap<>()).put("assignment", val);
        }

        List<String> subLabels = new ArrayList<>(subjectData.keySet());
        Collections.sort(subLabels);
        List<Double> subQuizVals = subLabels.stream().map(l -> subjectData.get(l).getOrDefault("quiz", 0.0)).collect(Collectors.toList());
        List<Double> subAssignVals = subLabels.stream().map(l -> subjectData.get(l).getOrDefault("assignment", 0.0)).collect(Collectors.toList());

        model.addAttribute("subLabels", subLabels);
        model.addAttribute("subQuizVals", subQuizVals);
        model.addAttribute("subAssignVals", subAssignVals);

        // [STEP 3] Xử lý dữ liệu biểu đồ: Phân phối xếp loại điểm (Excellent, Good, Average, Poor)
        List<Double> allQuizGrades = quizResultRepository.getAllGrades();
        List<Double> allAssignGrades = submissionRepository.getAllGrades();
        List<Double> allGrades = new ArrayList<>(allQuizGrades);
        allGrades.addAll(allAssignGrades);

        long excellent = allGrades.stream().filter(g -> g >= 8.5).count();
        long good = allGrades.stream().filter(g -> g >= 7.0 && g < 8.5).count();
        long average = allGrades.stream().filter(g -> g >= 5.0 && g < 7.0).count();
        long poor = allGrades.stream().filter(g -> g < 5.0).count();

        model.addAttribute("distLabels", Arrays.asList("Excellent (>=8.5)", "Good (7-8.4)", "Average (5-6.9)", "Poor (<5)"));
        model.addAttribute("distVals", Arrays.asList(excellent, good, average, poor));

        // [STEP 4] Xử lý dữ liệu biểu đồ: Xu hướng nộp bài trong 7 ngày gần nhất
        LocalDateTime startDate = LocalDateTime.now().minusDays(7).withHour(0).withMinute(0).withSecond(0).withNano(0);
        List<Object[]> trendRaw = submissionRepository.getSubmissionCountLast7Days(startDate);
        
        List<String> trendLabels = new ArrayList<>();
        List<Long> trendVals = new ArrayList<>();
        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("MMM dd");
        
        Map<String, Long> trendMap = new HashMap<>();
        for (Object[] row : trendRaw) {
            String dateStr = row[0].toString(); 
            trendMap.put(dateStr, (Long) row[1]);
        }

        // Điền dữ liệu cho đủ 7 ngày (kể cả những ngày không có lượt nộp bài nào)
        for (int i = 6; i >= 0; i--) {
            LocalDateTime d = LocalDateTime.now().minusDays(i);
            String key = d.toLocalDate().toString();
            trendLabels.add(d.format(dtf));
            trendVals.add(trendMap.getOrDefault(key, 0L));
        }

        model.addAttribute("trendLabels", trendLabels);
        model.addAttribute("trendVals", trendVals);

        // [STEP 5] Lấy danh sách các lớp học mới nhất để hiển thị nhanh
        List<ClassRoom> recentClasses = classRoomRepository.findByStatusTrue(
                PageRequest.of(0, 5, Sort.by(Sort.Direction.DESC, "id"))
        );
        model.addAttribute("recentClasses", recentClasses);

        model.addAttribute("activeMenu", "dashboard");
        model.addAttribute("title", "Dashboard");
        return "training/dashboard";
    }
}
