package com.example.project.service;

import com.example.project.entity.ClassRoom;
import com.example.project.entity.Setting;
import com.example.project.entity.User;
import com.example.project.entity.Subject;
import com.example.project.repository.ClassRoomRepository;
import com.example.project.repository.SettingRepository;
import com.example.project.repository.UserRepository;
import com.example.project.repository.SubjectRepository;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.example.project.util.ExcelUtils;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * [WHAT] Service quản lý nghiệp vụ liên quan đến Lớp học (ClassRoom).
 * 
 * [WHY] Trung tâm xử lý các thao tác quản lý danh sách lớp, phân bổ sinh viên
 * vào lớp,
 * kiểm soát sĩ số và tích hợp với quy trình đào tạo (môn học, giảng viên, học
 * kỳ).
 * 
 * [ANNOTATIONS]
 * - @Service: Đăng ký bean nghiệp vụ trong Spring Context.
 * - @RequiredArgsConstructor: Tự động inject các Repository và Service phụ
 * thuộc thông qua constructor.
 */
@Service
@RequiredArgsConstructor
public class ClassRoomService {
    private final ClassRoomRepository classRoomRepository;
    private final SettingRepository settingRepository;
    private final UserRepository userRepository;
    private final SubjectRepository subjectRepository;
    private final ClassSubjectTeacherService classSubjectTeacherService;

    /**
     * [WHAT] Lấy danh sách các lớp học có phân trang và áp dụng bộ lọc.
     * 
     * @param semesterId (Tùy chọn) ID học kỳ để lọc.
     * @param subjectId  (Tùy chọn) ID môn học để lọc.
     * @param status     (Tùy chọn) Trạng thái lớp (hoạt động/không).
     * @param search     (Tùy chọn) Từ khóa tìm kiếm mã lớp.
     * @param pageable   Đối tượng cấu hình phân trang.
     * @return Trang (Page) dữ liệu ClassRoom phù hợp với bộ lọc.
     */
    public Page<ClassRoom> getAllClasses(
            Long semesterId,
            Long subjectId,
            Boolean status,
            String search,
            Pageable pageable) {
        return classRoomRepository.findAllWithFilters(semesterId, subjectId, status, search, pageable);
    }

    /**
     * [WHAT] Tìm kiếm thông tin lớp học theo ID.
     * 
     * @param id ID duy nhất của lớp học.
     * @return Optional chứa thực thể ClassRoom nếu tìm thấy.
     */
    public Optional<ClassRoom> getClassById(Long id) {
        return classRoomRepository.findById(Objects.requireNonNull(id, "id must not be null"));
    }

    /**
     * [WHAT] Kiểm tra lớp học có đang ở trạng thái hoạt động hay không.
     * [WHY] Các giao diện GV/SV cần lọc bỏ hoặc chặn tương tác với các lớp đã đóng
     * (status != true).
     * 
     * @param classRoom Thực thể lớp học cần kiểm tra.
     * @return true nếu lớp đang hoạt động, ngược lại false.
     */
    public boolean isActiveClass(ClassRoom classRoom) {
        return classRoom != null && Boolean.TRUE.equals(classRoom.getStatus());
    }

    /**
     * [WHAT] Lấy toàn bộ danh sách lớp phục vụ việc chọn lựa trên giao diện
     * (Dropdown/Selection).
     * 
     * @return Danh sách ClassRoom được sắp xếp theo mã lớp tăng dần (không phân
     *         biệt hoa thường).
     */
    public List<ClassRoom> getAllClassesForSelection() {
        return classRoomRepository.findAll().stream()
                .sorted((left, right) -> {
                    String leftCode = left.getCode() == null ? "" : left.getCode();
                    String rightCode = right.getCode() == null ? "" : right.getCode();
                    return leftCode.compareToIgnoreCase(rightCode);
                })
                .toList();
    }

    /**
     * [WHAT] Lưu thông tin lớp học (tạo mới hoặc cập nhật) và gán danh sách môn
     * học.
     * 
     * [WHY] Quy trình này đảm bảo tính nhất quán giữa thông tin lớp và phân công
     * giảng dạy.
     * Áp dụng quy tắc "Soft deactivate" để bảo vệ các môn học đã được gán từ trước.
     * 
     * [ANNOTATIONS]
     * - @Transactional: Đảm bảo tính nguyên tử khi lưu lớp và đồng bộ hóa phân công
     * môn học.
     * 
     * @param classRoom  Thực thể lớp học cần lưu.
     * @param subjectIds Danh sách ID các môn học muốn gán cho lớp.
     * @return Thực thể ClassRoom đã được lưu thành công.
     * @throws IllegalArgumentException Nếu mã lớp trùng lặp hoặc gán môn học đang
     *                                  bị khóa.
     */
    @Transactional
    public ClassRoom saveClass(ClassRoom classRoom, List<Long> subjectIds) {
        // [STEP 1] Phân giải và chuẩn hóa thông tin lớp
        ClassRoom target = resolveClassRoomForSave(classRoom);
        normalizeClassRoom(target);

        // Round 1 Failed: ITCM03 - System allowed saving duplicate class codes,
        // triggering 500 error from DB constraints.
        // Fix: Added explicit existence check using Repository and throw
        // IllegalArgumentException for the Controller to handle.
        boolean duplicatedCode = target.getId() == null
                ? classRoomRepository.existsByCodeIgnoreCase(target.getCode())
                : classRoomRepository.existsByCodeIgnoreCaseAndIdNot(target.getCode(), target.getId());

        if (duplicatedCode) {
            throw new IllegalArgumentException("Class code already exists.");
        }

        // [STEP 2] Xử lý gán danh sách môn học và áp dụng logic bảo vệ dữ liệu cũ
        if (subjectIds != null && !subjectIds.isEmpty()) {
            List<Long> distinctIds = subjectIds.stream()
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
            List<Subject> subjects = subjectRepository.findAllById(distinctIds);
            if (subjects.size() != distinctIds.size()) {
                throw new IllegalArgumentException("One or more selected subjects are invalid.");
            }
            Set<Long> previouslyLinkedSubjectIds = new HashSet<>();
            if (target.getId() != null && target.getSubjects() != null) {
                previouslyLinkedSubjectIds = target.getSubjects().stream()
                        .filter(Objects::nonNull)
                        .map(Subject::getId)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet());
            }
            // Soft deactivate: inactive subjects already on this class may stay; only block
            // newly adding inactive.
            for (Subject s : subjects) {
                boolean active = Boolean.TRUE.equals(s.getStatus());
                boolean wasAlreadyLinked = previouslyLinkedSubjectIds.contains(s.getId());
                if (!active && !wasAlreadyLinked) {
                    throw new IllegalArgumentException(
                            "Inactive subjects cannot be added to a class. Remove \""
                                    + (s.getCode() != null ? s.getCode() : s.getId())
                                    + "\" or activate the subject first.");
                }
            }
            target.setSubjects(subjects);
        } else {
            target.setSubjects(new ArrayList<>());
        }

        // [STEP 3] Lưu thực thể và đồng bộ phân công giáo viên
        ClassRoom saved = classRoomRepository.save(target);
        // Keep per-subject teacher assignments in sync with selected subjects
        classSubjectTeacherService.syncSubjectsForClass(saved, saved.getSubjects());
        return saved;
    }

    /**
     * [WHAT] Xóa một lớp học khỏi hệ thống.
     * 
     * @param id ID lớp học cần xóa.
     * @throws Exception Nếu không tìm thấy lớp hoặc lớp vẫn còn sinh viên.
     */
    @Transactional
    public void deleteClass(Long id) throws Exception {
        ClassRoom classRoom = classRoomRepository.findById(id)
                .orElseThrow(() -> new Exception("Class not found"));

        // Round 1 Failed: ITCM05 - Class could be deleted even with active students,
        // leading to orphan records.
        // Fix: Added business rule to block deletion if class has enrolled students.
        if (classRoom.getStudents() != null && !classRoom.getStudents().isEmpty()) {
            throw new Exception("Cannot delete class with enrolled students.");
        }
        classRoomRepository.delete(classRoom);
    }

    /**
     * [WHAT] Thêm một sinh viên vào lớp học dựa trên mã số sinh viên (Roll Number).
     * 
     * [WHY] Kiểm soát sĩ số lớp học theo Capacity đã định và đảm bảo sinh viên tồn
     * tại trong hệ thống.
     * 
     * @param classId    ID lớp học.
     * @param rollNumber Mã số sinh viên (ví dụ: SV0001).
     * @throws Exception Nếu lớp đầy, sinh viên không tồn tại hoặc đã có mặt trong
     *                   lớp.
     */
    @Transactional
    public void addStudentToClass(Long classId, String rollNumber) throws Exception {
        ClassRoom classRoom = classRoomRepository.findById(Objects.requireNonNull(classId, "classId must not be null"))
                .orElseThrow(() -> new Exception("Class not found"));

        // [STEP 1] Kiểm tra sĩ số lớp hiện tại
        if (classRoom.getStudents().size() >= classRoom.getCapacity()) {
            throw new Exception("Class capacity exceeded!");
        }

        // [STEP 2] Xác thực sự tồn tại của sinh viên
        // Round 1 Failed: ITCM10 - Adding non-existent Roll Number failed silently
        // without user feedback.
        // Fix: Added explicit check for user existence and throw clear error message.
        User student = userRepository.findByRollNumber(rollNumber)
                .orElseThrow(() -> new Exception("Student with roll number " + rollNumber + " not found"));

        // [STEP 3] Thêm vào danh sách nếu chưa tồn tại
        if (!classRoom.getStudents().contains(student)) {
            classRoom.getStudents().add(student);
            classRoomRepository.save(classRoom);
        } else {
            throw new Exception("Student already in class");
        }
    }

    /**
     * [WHAT] Xóa sinh viên khỏi danh sách lớp.
     * 
     * @param classId   ID lớp học.
     * @param studentId ID của sinh viên.
     * @throws Exception Nếu không tìm thấy lớp.
     */
    @Transactional
    public void removeStudent(Long classId, Long studentId) throws Exception {
        ClassRoom classRoom = classRoomRepository.findById(Objects.requireNonNull(classId, "classId must not be null"))
                .orElseThrow(() -> new Exception("Class not found"));

        classRoom.getStudents().removeIf(s -> s.getId().equals(studentId));
        classRoomRepository.save(classRoom);
    }

    /**
     * [WHAT] Nhập danh sách sinh viên vào lớp hàng loạt từ tệp Excel.
     * 
     * @param classId ID lớp học.
     * @param file    Tệp Excel.
     * @throws Exception Lỗi tệp hoặc vượt quá sĩ số.
     */
    @Transactional
    public void importStudents(Long classId, MultipartFile file) throws Exception {
        ClassRoom classRoom = classRoomRepository.findById(Objects.requireNonNull(classId, "classId must not be null"))
                .orElseThrow(() -> new Exception("Class not found"));

        try (InputStream is = file.getInputStream(); Workbook workbook = new XSSFWorkbook(is)) {
            Sheet sheet = workbook.getSheetAt(0);
            Iterator<Row> rows = sheet.iterator();

            // Bỏ qua dòng tiêu đề
            if (rows.hasNext())
                rows.next();

            int addedCount = 0;
            while (rows.hasNext()) {
                Row currentRow = rows.next();
                Cell cell = currentRow.getCell(0);
                if (cell == null)
                    continue;

                String rollNumber = cell.getStringCellValue();

                // Kiểm tra giới hạn sĩ số
                if (classRoom.getStudents().size() >= classRoom.getCapacity()) {
                    throw new Exception("Capacity reached after adding " + addedCount + " students.");
                }

                Optional<User> studentOpt = userRepository.findByRollNumber(rollNumber);
                if (studentOpt.isPresent()) {
                    User student = studentOpt.get();
                    if (!classRoom.getStudents().contains(student)) {
                        classRoom.getStudents().add(student);
                        addedCount++;
                    }
                }
            }
            classRoomRepository.save(Objects.requireNonNull(classRoom, "classRoom must not be null"));
        }
    }

    /**
     * [WHAT] Tạo tệp Excel mẫu để nhập sinh viên.
     * 
     * @param classId ID lớp học.
     * @return Map chứa nội dung tệp (byte[]) và tên tệp.
     * @throws Exception Nếu không tìm thấy lớp.
     */
    public Map<String, Object> getStudentImportTemplate(Long classId) throws Exception {
        ClassRoom classRoom = classRoomRepository.findById(classId)
                .orElseThrow(() -> new Exception("Class not found"));

        String[] headers = { "Mã số sinh viên" };
        List<String[]> sampleData = List.of(
                new String[] { "SV00001" },
                new String[] { "SV00002" });

        byte[] content = ExcelUtils.createTemplate(headers, sampleData);
        String filename = "Mau_Import_SinhVien_" + classRoom.getCode().replaceAll("\\s+", "_") + ".xlsx";

        Map<String, Object> result = new HashMap<>();
        result.put("content", content);
        result.put("filename", filename);
        return result;
    }

    /**
     * [WHAT] Lấy danh sách các lớp học mà một sinh viên cụ thể đang tham gia.
     * 
     * @param studentId ID của sinh viên.
     * @return Danh sách ClassRoom sinh viên đã đăng ký.
     */
    public List<ClassRoom> getEnrolledClasses(Long studentId) {
        return classRoomRepository.findByStudentId(studentId);
    }

    /**
     * [WHAT] Lấy danh sách tất cả các lớp học mà một giáo viên được phân công giảng
     * dạy.
     * 
     * [WHY] Trích xuất dữ liệu từ bảng trung gian ClassSubjectTeacher và đảm bảo
     * danh sách trả về
     * là các lớp duy nhất (Unique) để hiển thị trên Dashboard.
     * 
     * @param teacherId ID của giáo viên.
     * @return Danh sách các lớp học (không trùng lặp).
     */
    public List<ClassRoom> getClassesByTeacherId(Long teacherId) {
        if (teacherId == null) {
            return List.of();
        }
        return classSubjectTeacherService.getAssignmentsForTeacher(teacherId, null).stream()
                .map(assignment -> assignment.getClassRoom())
                .filter(classRoom -> classRoom != null && classRoom.getId() != null)
                .collect(java.util.stream.Collectors.toMap(
                        ClassRoom::getId,
                        c -> c,
                        (a, b) -> a,
                        java.util.LinkedHashMap::new))
                .values()
                .stream()
                .toList();
    }

    /**
     * [WHAT] Lấy danh sách lớp học của sinh viên (bí danh của getEnrolledClasses).
     * 
     * @param studentId ID của sinh viên.
     * @return Danh sách các lớp học sinh viên đăng ký.
     */
    public List<ClassRoom> getClassesByStudentId(Long studentId) {
        return classRoomRepository.findByStudentId(studentId);
    }

    /**
     * [WHAT] Tìm kiếm học kỳ mới nhất (đang hoạt động) trong hệ thống.
     * [WHY] Dùng làm giá trị mặc định cho các bộ lọc dữ liệu khi người dùng mới
     * đăng nhập.
     * 
     * @return Optional chứa Setting học kỳ mới nhất.
     */
    public Optional<Setting> getLatestSemester() {
        return settingRepository.findFirstByTypeAndStatusTrueOrderByDisplayOrderDescSettingIdDesc("SEMESTER");
    }

    /**
     * [WHAT] Liệt kê tất cả các học kỳ đang ở trạng thái hoạt động.
     * 
     * @return Danh sách các Setting loại SEMESTER đang active.
     */
    public List<Setting> getActiveSemesters() {
        return settingRepository.findByTypeAndStatusTrue("SEMESTER");
    }

    /**
     * [WHAT] Lấy danh sách lớp giáo viên dạy trong một học kỳ cụ thể.
     * 
     * @param teacherId  ID của giáo viên.
     * @param semesterId ID của học kỳ.
     * @return Danh sách các lớp học duy nhất giáo viên phụ trách trong kỳ đó.
     */
    public List<ClassRoom> getClassesByTeacherIdAndSemester(Long teacherId, Long semesterId) {
        if (semesterId == null || teacherId == null) {
            return List.of();
        }
        return classSubjectTeacherService.getAssignmentsForTeacher(teacherId, semesterId).stream()
                .map(assignment -> assignment.getClassRoom())
                .filter(classRoom -> classRoom != null && classRoom.getId() != null)
                .collect(java.util.stream.Collectors.toMap(
                        ClassRoom::getId,
                        c -> c,
                        (a, b) -> a,
                        java.util.LinkedHashMap::new))
                .values()
                .stream()
                .toList();
    }

    /**
     * [WHAT] Lấy danh sách lớp sinh viên học trong một học kỳ cụ thể.
     * 
     * @param studentId  ID của sinh viên.
     * @param semesterId ID của học kỳ.
     * @return Danh sách các lớp học sinh viên đăng ký trong kỳ đó.
     */
    public List<ClassRoom> getClassesByStudentIdAndSemester(Long studentId, Long semesterId) {
        if (semesterId == null) {
            return List.of();
        }
        return classRoomRepository.findByStudentIdAndSemesterId(studentId, semesterId);
    }

    /**
     * [WHAT] Lấy danh sách lớp của giáo viên trong học kỳ hiện hành.
     * 
     * @param teacherId ID của giáo viên.
     * @return Danh sách lớp học trong kỳ mới nhất.
     */
    public List<ClassRoom> getClassesByTeacherIdForLatestSemester(Long teacherId) {
        Optional<Setting> latestSemester = getLatestSemester();
        if (latestSemester.isEmpty()) {
            return List.of();
        }

        return getClassesByTeacherIdAndSemester(teacherId, latestSemester.get().getId());
    }

    /**
     * [WHAT] Lấy danh sách lớp của sinh viên trong học kỳ hiện hành.
     * 
     * @param studentId ID của sinh viên.
     * @return Danh sách lớp học trong kỳ mới nhất.
     */
    public List<ClassRoom> getClassesByStudentIdForLatestSemester(Long studentId) {
        Optional<Setting> latestSemester = getLatestSemester();
        if (latestSemester.isEmpty()) {
            return List.of();
        }

        return classRoomRepository.findByStudentIdAndSemesterId(studentId, latestSemester.get().getId());
    }

    /**
     * [WHAT] Kiểm tra sinh viên có thuộc danh sách lớp hay không (Bảo mật).
     * 
     * @param classId   ID lớp học.
     * @param studentId ID sinh viên.
     * @return true nếu sinh viên có trong lớp, ngược lại false.
     */
    public boolean isStudentAssignedToClass(Long classId, Long studentId) {
        return classRoomRepository.existsByIdAndStudents_Id(classId, studentId);
    }

    /**
     * [WHAT] Kiểm tra giáo viên có dạy bất kỳ môn nào trong lớp hay không (Bảo
     * mật).
     * 
     * @param classId   ID lớp học.
     * @param teacherId ID giáo viên.
     * @return true nếu giáo viên có dạy môn nào trong lớp, ngược lại false.
     */
    public boolean isTeacherAssignedToClass(Long classId, Long teacherId) {
        if (classId == null || teacherId == null) {
            return false;
        }
        return classSubjectTeacherService.isTeacherAssignedToClass(classId, teacherId);
    }

    /**
     * [WHAT] Chuẩn hóa thông tin lớp học trước khi lưu.
     * [WHY] Đồng bộ định dạng mã lớp (viết hoa, không khoảng trắng thừa) để tránh
     * lỗi đối soát dữ liệu.
     * 
     * @param classRoom Thực thể lớp học cần chuẩn hóa.
     */
    private void normalizeClassRoom(ClassRoom classRoom) {
        ClassRoom safeClassRoom = Objects.requireNonNull(classRoom, "classRoom must not be null");

        if (safeClassRoom.getCode() != null) {
            safeClassRoom.setCode(safeClassRoom.getCode().trim().toUpperCase(Locale.ROOT));
        }
    }

    /**
     * [WHAT] Phân giải thực thể lớp học cho thao tác cập nhật (Update).
     * 
     * @param incomingClassRoom Dữ liệu lớp học nhận từ yêu cầu.
     * @return Thực thể ClassRoom đã được nạp dữ liệu cũ.
     */
    private ClassRoom resolveClassRoomForSave(ClassRoom incomingClassRoom) {
        ClassRoom safeIncoming = Objects.requireNonNull(incomingClassRoom, "classRoom must not be null");
        if (safeIncoming.getId() == null) {
            return safeIncoming;
        }

        Long classId = Objects.requireNonNull(safeIncoming.getId(), "class id must not be null");
        ClassRoom existingClassRoom = classRoomRepository.findById(classId)
                .orElseThrow(() -> new IllegalArgumentException("Class not found."));

        existingClassRoom.setCode(safeIncoming.getCode());
        existingClassRoom.setStatus(safeIncoming.getStatus());
        existingClassRoom.setCapacity(safeIncoming.getCapacity());
        existingClassRoom.setSemester(safeIncoming.getSemester());
        // Teacher assignment is managed per subject (class_subject_teacher). Keep
        // legacy homeroom teacher unchanged
        // unless explicitly provided (e.g., admin API or future UI).
        if (safeIncoming.getTeacher() != null) {
            existingClassRoom.setTeacher(safeIncoming.getTeacher());
        }
        return existingClassRoom;
    }
}