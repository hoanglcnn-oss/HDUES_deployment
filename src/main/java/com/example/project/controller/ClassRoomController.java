package com.example.project.controller;

import com.example.project.entity.ClassRoom;
import com.example.project.entity.Setting;
import com.example.project.entity.User;
import com.example.project.repository.SettingRepository;
import com.example.project.service.ClassRoomService;
import com.example.project.service.ClassSubjectTeacherService;
import com.example.project.service.SubjectService;
import com.example.project.repository.UserRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import java.beans.PropertyEditorSupport;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Map;

/**
 * [WHAT] Controller quản lý các lớp học (ClassRoom) dành cho bộ phận đào tạo.
 * 
 * [WHY] Cung cấp các chức năng quản lý vòng đời lớp học bao gồm: liệt kê danh
 * sách (có lọc và phân trang),
 * tạo mới, chỉnh sửa thông tin, phân công giáo viên giảng dạy và quản lý danh
 * sách sinh viên tham gia.
 * 
 * [ANNOTATIONS]
 * - @Controller: Đánh dấu class là Spring MVC Controller xử lý các HTTP request
 * và trả về View.
 * - @RequestMapping("/training/classes"): Thiết lập tiền tố URL cho tất cả các
 * thao tác quản lý lớp học.
 * - @RequiredArgsConstructor: Tự động tạo constructor cho các final fields, hỗ
 * trợ Dependency Injection.
 */
@Controller
@RequestMapping("/training/classes")
@RequiredArgsConstructor
public class ClassRoomController {
    private final ClassRoomService classRoomService;
    private final SubjectService subjectService;
    private final UserRepository userRepository;
    private final SettingRepository settingRepository;
    private final ClassSubjectTeacherService classSubjectTeacherService;

    /**
     * [WHAT] Đăng ký các PropertyEditor tùy chỉnh để chuyển đổi dữ liệu từ form
     * sang thực thể (Entity).
     * 
     * [WHY] Giúp Spring tự động ánh xạ các ID (chuỗi số) từ HTTP request thành các
     * đối tượng Setting hoặc User
     * tương ứng thông qua việc truy vấn Database, giảm thiểu code chuyển đổi thủ
     * công trong các Controller Method.
     * 
     * [ANNOTATIONS]
     * - @InitBinder: Đánh dấu method này dùng để cấu hình WebDataBinder cho các yêu
     * cầu đến Controller này.
     * 
     * @param binder Đối tượng binder dùng để đăng ký các editor.
     */
    @InitBinder
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(Setting.class, new SettingPropertyEditor(settingRepository));
        binder.registerCustomEditor(User.class, new UserPropertyEditor(userRepository));
    }

    /**
     * [WHAT] Hiển thị danh sách các lớp học với các bộ lọc và phân trang.
     * 
     * [WHY] Hỗ trợ người dùng tìm kiếm lớp học linh hoạt. Đặc biệt, logic mặc định
     * sẽ tự động chọn
     * học kỳ mới nhất (Latest Semester) trong lần tải trang đầu tiên để tối ưu trải
     * nghiệm người dùng.
     * 
     * @param semesterId ID học kỳ cần lọc (mặc định lấy học kỳ mới nhất nếu để
     *                   trống).
     * @param subjectId  ID môn học cần lọc.
     * @param status     Trạng thái lớp học (Hoạt động/Ngừng hoạt động).
     * @param search     Từ khóa tìm kiếm theo mã hoặc tên lớp.
     * @param page       Số trang hiện tại (mặc định 0).
     * @param size       Số bản ghi trên mỗi trang (mặc định 10).
     * @param model      Đối tượng truyền dữ liệu xuống giao diện.
     * @return Tên template "training/classes/list" để hiển thị danh sách.
     */
    @GetMapping
    public String listClasses(
            @RequestParam(name = "semesterId", required = false) Long semesterId,
            @RequestParam(name = "subjectId", required = false) Long subjectId,
            @RequestParam(name = "status", required = false) Boolean status,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size,
            Model model) {

        Long filterSemesterId = semesterId;

        // [STEP 1] Xử lý logic chọn học kỳ mặc định
        if (semesterId == null) {
            // Lần đầu tải trang: mặc định lấy học kỳ mới nhất
            Setting latest = classRoomService.getLatestSemester().orElse(null);
            if (latest != null) {
                semesterId = latest.getId();
                filterSemesterId = latest.getId();
            }
        } else if (semesterId == -1) {
            // Trường hợp người dùng chọn "Tất cả học kỳ"
            filterSemesterId = null;
        }

        // [STEP 2] Thực hiện truy vấn dữ liệu có phân trang
        Pageable pageable = PageRequest.of(page, size);
        Page<ClassRoom> classPage = classRoomService.getAllClasses(filterSemesterId, subjectId, status, search,
                pageable);

        // [STEP 3] Đổ dữ liệu và danh mục phụ trợ (semesters, subjects) vào Model
        model.addAttribute("classes", classPage.getContent());
        model.addAttribute("currentPage", page);
        model.addAttribute("totalPages", classPage.getTotalPages());
        model.addAttribute("semesters", settingRepository.findByTypeAndStatus("SEMESTER", true));
        model.addAttribute("subjects", subjectService.getAllSubjects(null, Pageable.unpaged()).getContent());
        model.addAttribute("semesterId", semesterId);
        model.addAttribute("subjectId", subjectId);
        model.addAttribute("status", status);
        model.addAttribute("search", search);
        model.addAttribute("activeMenu", "classes");

        return "training/classes/list";
    }

    /**
     * [WHAT] Hiển thị form tạo mới lớp học.
     * 
     * @param model Model để khởi tạo đối tượng ClassRoom trống và danh mục phụ trợ.
     * @return Tên template "training/classes/form".
     */
    @GetMapping("/new")
    public String showCreateForm(Model model) {
        model.addAttribute("classRoom", new ClassRoom());
        populateClassForm(model);
        return "training/classes/form";
    }

    /**
     * [WHAT] Xử lý việc lưu thông tin lớp học (tạo mới hoặc cập nhật).
     * 
     * [WHY] Thực hiện kiểm tra lỗi định dạng dữ liệu (validation) và kiểm tra
     * nghiệp vụ (mã lớp trùng lặp)
     * trước khi lưu trữ vào Database.
     * 
     * [ANNOTATIONS]
     * - @Valid: Kích hoạt kiểm tra các ràng buộc dữ liệu trên Entity ClassRoom.
     * - @ModelAttribute: Liên kết dữ liệu từ form vào đối tượng Java.
     * 
     * @param classRoom          Đối tượng lớp học chứa thông tin từ form.
     * @param result             Đối tượng chứa kết quả quá trình validation.
     * @param subjectIds         Danh sách ID các môn học được gán cho lớp này.
     * @param model              Model để trả lại dữ liệu form nếu có lỗi.
     * @param redirectAttributes Dùng để truyền thông báo thành công sau khi
     *                           redirect.
     * @return Redirect về trang danh sách nếu thành công, hoặc trả lại form nếu có
     *         lỗi.
     */
    @PostMapping
    public String saveClass(
            @Valid @ModelAttribute("classRoom") ClassRoom classRoom,
            BindingResult result,
            @RequestParam(value = "subjectIds", required = false) List<Long> subjectIds,
            Model model,
            RedirectAttributes redirectAttributes) {

        // [STEP 1] Kiểm tra lỗi validation cơ bản (NotNull, Size,...)
        if (result.hasErrors()) {
            populateClassForm(model);
            return "training/classes/form";
        }

        boolean isCreate = classRoom.getId() == null;

        try {
            // [STEP 2] Gọi service để thực hiện lưu trữ kèm danh sách môn học
            classRoomService.saveClass(classRoom, subjectIds);

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    isCreate ? "Class created successfully!" : "Class updated successfully!");
            return "redirect:/training/classes";

        } catch (IllegalArgumentException e) {
            // [STEP 3] Xử lý lỗi nghiệp vụ: Ví dụ mã lớp đã tồn tại
            populateClassForm(model);
            String errorMessage = e.getMessage();
            result.rejectValue("code", "duplicate", errorMessage == null ? "Class code already exists." : errorMessage);
            return "training/classes/form";
        } catch (Exception e) {
            // [STEP 4] Xử lý các lỗi hệ thống không mong đợi khác
            e.printStackTrace();
            populateClassForm(model);
            result.reject("saveError", "Unable to save class right now. Please try again.");
            return "training/classes/form";
        }
    }

    /**
     * [WHAT] Lấy môn học đầu tiên của lớp và chuyển hướng sang trang quản lý bài
     * học.
     * 
     * @param classId ID của lớp học cần xem nội dung bài học.
     * @return Lệnh redirect tới trang quản lý bài học của môn đầu tiên trong lớp.
     */
    @GetMapping("/{classId}/subjects")
    public String listSubjectsForClass(@PathVariable Long classId) {
        var classRoom = classRoomService.getClassById(classId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid class Id: " + classId));
        var subjects = classRoom.getSubjects();

        // Đảm bảo lớp phải có ít nhất một môn học để điều hướng
        if (subjects == null || subjects.isEmpty()) {
            throw new IllegalArgumentException("No subjects linked to class: " + classId);
        }

        return "redirect:/training/manage-lessons?subjectId=" + subjects.get(0).getId();
    }

    /**
     * [WHAT] Hiển thị thông tin chi tiết của một lớp học.
     * 
     * [WHY] Trang chi tiết là nơi tập trung các thao tác quản trị con: Phân công
     * giáo viên cho từng môn
     * và quản lý danh sách sinh viên (Thêm/Xóa/Import).
     * 
     * @param id    ID của lớp học cần xem chi tiết.
     * @param model Model truyền dữ liệu lớp học, danh sách giáo viên và bản đồ phân
     *              công.
     * @return Tên template "training/classes/details".
     */
    @GetMapping("/{id}")
    public String showDetails(@PathVariable Long id, Model model) {
        ClassRoom classRoom = classRoomService.getClassById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid class Id:" + id));

        model.addAttribute("classRoom", classRoom);
        model.addAttribute("teachers", userRepository.findByRole_ValueAndStatus("Teacher", true));
        // Lấy bản đồ môn học -> ID giáo viên để hiển thị các dropdown đã chọn
        model.addAttribute("subjectTeacherIdMap", classSubjectTeacherService.buildSubjectTeacherIdMap(id));
        model.addAttribute("lessons", java.util.Collections.emptyList());
        model.addAttribute("activeMenu", "classes");

        return "training/classes/details";
    }

    /**
     * [WHAT] Lưu cấu hình phân công giáo viên cho từng môn học trong lớp.
     * 
     * @param id                 ID của lớp học đang cấu hình.
     * @param params             Bản đồ chứa tất cả các cặp SubjectID-TeacherID từ
     *                           giao diện.
     * @param redirectAttributes Truyền thông báo kết quả.
     * @return Redirect về trang chi tiết lớp học.
     */
    @PostMapping("/{id}/subject-teachers")
    public String saveSubjectTeachers(
            @PathVariable Long id,
            @RequestParam java.util.Map<String, String> params,
            RedirectAttributes redirectAttributes) {
        try {
            java.util.Map<Long, Long> teacherBySubject = new java.util.HashMap<>();
            // [STEP 1] Lọc và phân tách các tham số có tiền tố "teacherForSubject_"
            params.forEach((key, value) -> {
                if (key == null || !key.startsWith("teacherForSubject_"))
                    return;
                String sidStr = key.substring("teacherForSubject_".length());
                if (sidStr.isBlank())
                    return;
                Long subjectId = Long.parseLong(sidStr);
                Long teacherId = (value == null || value.isBlank()) ? null : Long.parseLong(value);
                teacherBySubject.put(subjectId, teacherId);
            });

            // [STEP 2] Gọi service thực hiện lưu hoặc cập nhật hàng loạt các phân công
            classSubjectTeacherService.upsertTeacherAssignments(id, teacherBySubject);
            redirectAttributes.addFlashAttribute("successMessage", "Teacher assignments saved.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to save teacher assignments: " + e.getMessage());
        }
        return "redirect:/training/classes/" + id;
    }

    /**
     * [WHAT] Hiển thị form chỉnh sửa thông tin lớp học hiện có.
     * 
     * @param id    ID của lớp học cần sửa.
     * @param model Model chứa dữ liệu lớp học hiện tại.
     * @return Tên template form chỉnh sửa lớp học.
     */
    @GetMapping("/edit/{id}")
    public String showEditForm(@PathVariable Long id, Model model) {
        ClassRoom classRoom = classRoomService.getClassById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid class Id:" + id));
        model.addAttribute("classRoom", classRoom);
        populateClassForm(model);
        return "training/classes/form";
    }

    /**
     * [WHAT] Thêm một sinh viên vào lớp dựa trên mã số sinh viên (Roll Number).
     * 
     * @param id                 ID lớp học.
     * @param rollNumber         Mã số sinh viên của sinh viên cần thêm.
     * @param redirectAttributes Thông báo kết quả.
     * @return Redirect về trang chi tiết lớp học.
     */
    @PostMapping("/{id}/students/add")
    public String addStudent(
            @PathVariable Long id,
            @RequestParam("rollNumber") String rollNumber,
            RedirectAttributes redirectAttributes) {
        try {
            classRoomService.addStudentToClass(id, rollNumber);
            redirectAttributes.addFlashAttribute("successMessage", "Student added successfully!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/training/classes/" + id;
    }

    /**
     * [WHAT] Xóa sinh viên khỏi danh sách lớp học.
     * 
     * @param id                 ID lớp học.
     * @param studentId          ID thực thể User của sinh viên cần xóa.
     * @param redirectAttributes Thông báo kết quả.
     * @return Redirect về trang chi tiết lớp học.
     */
    @PostMapping("/{id}/students/remove/{studentId}")
    public String removeStudent(
            @PathVariable Long id,
            @PathVariable Long studentId,
            RedirectAttributes redirectAttributes) {
        try {
            classRoomService.removeStudent(id, studentId);
            redirectAttributes.addFlashAttribute("successMessage", "Student removed successfully!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/training/classes/" + id;
    }

    /**
     * [WHAT] Nhập danh sách sinh viên vào lớp học từ file Excel.
     * 
     * @param id   ID lớp học mục tiêu.
     * @param file Đối tượng file Excel tải lên.
     * @return Redirect về trang chi tiết lớp học kèm thông báo kết quả import.
     */
    @PostMapping("/{id}/students/import")
    public String importStudents(
            @PathVariable Long id,
            @RequestParam("file") MultipartFile file,
            RedirectAttributes redirectAttributes) {
        try {
            classRoomService.importStudents(id, file);
            redirectAttributes.addFlashAttribute("successMessage", "Students imported successfully!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/training/classes/" + id;
    }

    /**
     * [WHAT] Tải xuống file mẫu Excel dùng để import sinh viên vào lớp cụ thể.
     * 
     * @param id ID của lớp học (dùng để định danh file tải về).
     * @return ResponseEntity chứa mảng byte dữ liệu file Excel mẫu.
     */
    @GetMapping("/{id}/students/import/template")
    public ResponseEntity<byte[]> downloadStudentTemplate(@PathVariable Long id) {
        try {
            Map<String, Object> templateData = classRoomService.getStudentImportTemplate(id);
            byte[] content = (byte[]) templateData.get("content");
            String filename = (String) templateData.get("filename");

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                    .contentType(MediaType
                            .parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(content);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * [WHAT] Đường dẫn cũ để xem bài học của lớp (Legacy Route).
     * Chuyển hướng sang trang quản lý bài học chính thức.
     * 
     * @param classId   ID lớp học.
     * @param subjectId ID môn học.
     * @return Redirect sang "/training/manage-lessons".
     */
    @GetMapping("/{classId}/subjects/{subjectId}/lessons")
    public String listLessonsByClass(
            @PathVariable Long classId,
            @PathVariable Long subjectId) {
        return "redirect:/training/manage-lessons?subjectId=" + subjectId;
    }

    /**
     * [WHAT] Trình biên tập tùy chỉnh cho thực thể User.
     * [WHY] Chuyển đổi ID nhận từ form thành đối tượng User hoàn chỉnh từ Database.
     */
    private static class UserPropertyEditor extends PropertyEditorSupport {
        private final UserRepository userRepository;

        public UserPropertyEditor(UserRepository userRepository) {
            this.userRepository = userRepository;
        }

        @Override
        public void setAsText(String text) {
            if (text == null || text.isBlank()) {
                setValue(null);
            } else {
                setValue(userRepository.findById(Long.parseLong(text)).orElse(null));
            }
        }
    }

    /**
     * [WHAT] Chuẩn bị dữ liệu danh mục cho các form liên quan đến lớp học.
     * 
     * @param model Đối tượng Model để add các thuộc tính danh mục.
     */
    private void populateClassForm(Model model) {
        ClassRoom cr = (ClassRoom) model.getAttribute("classRoom");
        // Đảm bảo dữ liệu lớp học được đồng bộ mới nhất nếu đang ở chế độ chỉnh sửa
        if (cr != null && cr.getId() != null) {
            cr = classRoomService.getClassById(cr.getId()).orElse(cr);
            model.addAttribute("classRoom", cr);
        }
        model.addAttribute("subjects", subjectService.getSubjectsForClassAssignmentForm(cr));
        model.addAttribute("semesters", settingRepository.findByTypeAndStatus("SEMESTER", true));
        model.addAttribute("activeMenu", "classes");
    }

    /**
     * [WHAT] Trình biên tập tùy chỉnh cho thực thể Setting (ví dụ: Học kỳ).
     */
    private static class SettingPropertyEditor extends PropertyEditorSupport {
        private final SettingRepository settingRepository;

        public SettingPropertyEditor(SettingRepository settingRepository) {
            this.settingRepository = settingRepository;
        }

        @Override
        public void setAsText(String text) {
            if (text == null || text.isBlank()) {
                setValue(null);
            } else {
                setValue(settingRepository.findById(Long.parseLong(text)).orElse(null));
            }
        }
    }
}
