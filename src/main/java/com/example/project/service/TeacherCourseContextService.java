package com.example.project.service;

import com.example.project.entity.ClassRoom;
import com.example.project.entity.Lesson;
import com.example.project.entity.Subject;
import com.example.project.repository.MaterialRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

import java.util.Comparator;
import java.util.List;

/**
 * [WHAT] Service hỗ trợ quản lý ngữ cảnh hiển thị nội dung bài học (Sidebar) cho Giáo viên.
 * 
 * [WHY] Đảm bảo danh sách "Nội dung bài học" hiển thị đồng nhất trên tất cả các trang 
 * của giáo viên (Quản lý Quiz, Chấm điểm bài tập, Danh sách bài nộp), giúp việc điều hướng 
 * trong môn học luôn nhất quán và thuận tiện.
 * 
 * [ANNOTATIONS]
 * - @Component: Đăng ký bean trong Spring Context.
 * - @RequiredArgsConstructor: Inject LessonService và MaterialRepository tự động thông qua constructor.
 */
@Component
@RequiredArgsConstructor
public class TeacherCourseContextService {

    private final LessonService lessonService;
    private final MaterialRepository materialRepository;

    /**
     * [WHAT] Nạp danh sách bài học và tài liệu tương ứng vào Model để hiển thị Sidebar.
     * 
     * [WHY] Tự động thực hiện các thao tác truy vấn và sắp xếp bài học theo đúng thứ tự 
     * để View có thể render giao diện Sidebar mà không cần xử lý logic phức tạp.
     * 
     * @param model Đối tượng Model của Spring MVC.
     * @param classRoom Thực thể lớp học hiện tại.
     * @param selectedSubject Thực thể môn học đang chọn.
     * @param currentLessonId (Tùy chọn) ID bài học hiện tại để đánh dấu trạng thái "Active" trên Sidebar.
     */
    public void addCourseSidebar(Model model, ClassRoom classRoom, Subject selectedSubject, Long currentLessonId) {
        if (classRoom == null || classRoom.getId() == null || selectedSubject == null || selectedSubject.getId() == null) {
            return;
        }
        List<Lesson> lessons = lessonService.getLessonsBySubjectId(selectedSubject.getId()).stream()
                .sorted(Comparator.comparing(Lesson::getLessonOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Lesson::getTitle, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
        for (Lesson ls : lessons) {
            ls.setMaterials(materialRepository.findAccessibleByLessonIdAndClassId(ls.getId(), classRoom.getId()));
        }
        model.addAttribute("courseCtxShow", Boolean.TRUE);
        model.addAttribute("courseCtxClassRoom", classRoom);
        model.addAttribute("courseCtxSelectedSubject", selectedSubject);
        model.addAttribute("courseCtxLessons", lessons);
        model.addAttribute("courseCtxCurrentLessonId", currentLessonId);
    }
}
