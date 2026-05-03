package com.example.project.service;

import com.example.project.entity.ClassRoom;
import com.example.project.entity.ClassSubjectTeacher;
import com.example.project.entity.Subject;
import com.example.project.entity.User;
import com.example.project.repository.ClassSubjectTeacherRepository;
import com.example.project.repository.SubjectRepository;
import com.example.project.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * [WHAT] Service quản lý việc phân công Giảng viên phụ trách các Môn học trong từng Lớp cụ thể.
 * 
 * [WHY] Dự án HDUES_v2 quản lý đào tạo theo mô hình Lớp - Môn - Giáo viên. Một lớp có nhiều môn, 
 * mỗi môn có thể do một giáo viên khác nhau đảm nhiệm. Service này đảm bảo tính nhất quán 
 * của các mối quan hệ này (bảng trung gian ClassSubjectTeacher).
 * 
 * [ANNOTATIONS]
 * - @Service: Đăng ký bean nghiệp vụ.
 * - @RequiredArgsConstructor: Tự động tạo constructor inject các Repository phụ thuộc.
 */
@Service
@RequiredArgsConstructor
public class ClassSubjectTeacherService {
    private final ClassSubjectTeacherRepository classSubjectTeacherRepository;
    private final SubjectRepository subjectRepository;
    private final UserRepository userRepository;

    /**
     * [WHAT] Lấy danh sách tất cả các phân công (Môn - GV) của một lớp học.
     * 
     * @param classId ID lớp học.
     * @return Danh sách các thực thể ClassSubjectTeacher thuộc về lớp đó.
     */
    public List<ClassSubjectTeacher> getAssignmentsForClass(Long classId) {
        return classSubjectTeacherRepository.findByClassRoom_Id(Objects.requireNonNull(classId));
    }

    /**
     * [WHAT] Kiểm tra giáo viên có dạy bất kỳ môn nào trong lớp hay không.
     * 
     * @param classId ID lớp học.
     * @param teacherId ID giáo viên.
     * @return true nếu giáo viên có ít nhất một môn trong lớp, ngược lại false.
     */
    public boolean isTeacherAssignedToClass(Long classId, Long teacherId) {
        return classSubjectTeacherRepository.existsByClassRoom_IdAndTeacher_Id(
                Objects.requireNonNull(classId),
                Objects.requireNonNull(teacherId)
        );
    }

    /**
     * [WHAT] Kiểm tra giáo viên có dạy một môn cụ thể trong lớp hay không.
     * [WHY] Dùng để phân quyền truy cập vào nội dung bài học/tài liệu của môn đó.
     * 
     * @param classId ID lớp học.
     * @param subjectId ID môn học.
     * @param teacherId ID giáo viên.
     * @return true nếu giáo viên phụ trách đúng cặp (Lớp, Môn) đó, ngược lại false.
     */
    public boolean isTeacherAssignedToClassSubject(Long classId, Long subjectId, Long teacherId) {
        return classSubjectTeacherRepository.existsByClassRoom_IdAndSubject_IdAndTeacher_Id(
                Objects.requireNonNull(classId),
                Objects.requireNonNull(subjectId),
                Objects.requireNonNull(teacherId)
        );
    }

    /**
     * [WHAT] Lấy danh sách các lớp/môn giáo viên phụ trách, có thể lọc theo học kỳ.
     * [WHY] Phục vụ hiển thị Dashboard cá nhân của Giáo viên.
     * 
     * @param teacherId ID giáo viên.
     * @param semesterId (Tùy chọn) ID học kỳ.
     * @return Danh sách phân công thuộc các lớp đang hoạt động (status = true).
     */
    public List<ClassSubjectTeacher> getAssignmentsForTeacher(Long teacherId, Long semesterId) {
        Long safeTeacherId = Objects.requireNonNull(teacherId);
        List<ClassSubjectTeacher> raw = semesterId == null
                ? classSubjectTeacherRepository.findByTeacher_Id(safeTeacherId)
                : classSubjectTeacherRepository.findByTeacher_IdAndClassRoom_Semester_Id(safeTeacherId, semesterId);
        return raw.stream()
                .filter(a -> a.getClassRoom() != null && Boolean.TRUE.equals(a.getClassRoom().getStatus()))
                .toList();
    }

    /**
     * [WHAT] Xây dựng bản đồ ánh xạ từ ID môn học sang ID giáo viên trong một lớp.
     * [WHY] Giúp Controller xử lý nhanh dữ liệu từ form (thường nhận theo cặp key-value).
     * 
     * @param classId ID lớp học.
     * @return Map với key là Subject ID và value là Teacher ID (có thể null).
     */
    public Map<Long, Long> buildSubjectTeacherIdMap(Long classId) {
        // Collectors.toMap does not allow null values; teacherId can be null (unassigned).
        Map<Long, Long> result = new LinkedHashMap<>();
        for (ClassSubjectTeacher assignment : getAssignmentsForClass(classId)) {
            if (assignment == null || assignment.getSubject() == null || assignment.getSubject().getId() == null) {
                continue;
            }
            Long subjectId = assignment.getSubject().getId();
            Long teacherId = assignment.getTeacher() != null ? assignment.getTeacher().getId() : null;
            result.put(subjectId, teacherId);
        }
        return result;
    }

    /**
     * [WHAT] Đồng bộ hóa danh sách môn học của lớp với bảng phân công giáo viên.
     * 
     * [WHY] Khi lớp học thêm/bớt môn học, bảng ClassSubjectTeacher phải được cập nhật tương ứng 
     * để tránh mâu thuẫn dữ liệu hoặc lỗi khóa ngoại.
     * 
     * @param classRoom Thực thể lớp học.
     * @param subjects Danh sách môn học mới của lớp.
     */
    @Transactional
    public void syncSubjectsForClass(ClassRoom classRoom, List<Subject> subjects) {
        ClassRoom safeClass = Objects.requireNonNull(classRoom, "classRoom must not be null");
        Long classId = Objects.requireNonNull(safeClass.getId(), "classRoom.id must not be null");
        List<Subject> safeSubjects = subjects == null ? List.of() : subjects.stream().filter(Objects::nonNull).toList();

        // [STEP 1] Lấy danh sách phân công hiện tại trong Database
        Map<Long, ClassSubjectTeacher> existingBySubjectId = classSubjectTeacherRepository.findByClassRoom_Id(classId).stream()
                .filter(a -> a.getSubject() != null && a.getSubject().getId() != null)
                .collect(Collectors.toMap(a -> a.getSubject().getId(), a -> a));

        Set<Long> desiredSubjectIds = safeSubjects.stream()
                .map(Subject::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        // [STEP 2] Xóa các bản ghi phân công của những môn học không còn thuộc lớp
        for (ClassSubjectTeacher existing : existingBySubjectId.values()) {
            Long sid = existing.getSubject().getId();
            if (!desiredSubjectIds.contains(sid)) {
                classSubjectTeacherRepository.delete(existing);
            }
        }

        // [STEP 3] Tạo mới bản ghi phân công cho các môn học mới (Giáo viên để trống - unassigned)
        for (Subject subject : safeSubjects) {
            Long sid = subject.getId();
            if (sid == null) continue;
            if (!existingBySubjectId.containsKey(sid)) {
                ClassSubjectTeacher assignment = new ClassSubjectTeacher();
                assignment.setClassRoom(safeClass);
                assignment.setSubject(subject);
                assignment.setTeacher(null);
                classSubjectTeacherRepository.save(assignment);
            }
        }
    }

    /**
     * [WHAT] Cập nhật hoặc thêm mới (Upsert) phân công giáo viên cho các môn trong lớp.
     * 
     * @param classId ID lớp học.
     * @param teacherIdBySubjectId Map chứa cấu hình (SubjectID -> TeacherID).
     */
    @Transactional
    public void upsertTeacherAssignments(Long classId, Map<Long, Long> teacherIdBySubjectId) {
        Long safeClassId = Objects.requireNonNull(classId, "classId must not be null");
        Map<Long, Long> safeMap = teacherIdBySubjectId == null ? Map.of() : teacherIdBySubjectId;

        for (Map.Entry<Long, Long> entry : safeMap.entrySet()) {
            Long subjectId = entry.getKey();
            if (subjectId == null) continue;

            Long teacherId = entry.getValue();
            User teacher = teacherId == null ? null : userRepository.findById(teacherId).orElse(null);
            Subject subject = subjectRepository.findById(subjectId).orElse(null);
            if (subject == null) continue;

            // [STEP 1] Tìm bản ghi phân công hiện tại hoặc khởi tạo mới nếu chưa có
            ClassSubjectTeacher assignment = classSubjectTeacherRepository
                    .findByClassRoom_IdAndSubject_Id(safeClassId, subjectId)
                    .orElseGet(() -> {
                        ClassSubjectTeacher created = new ClassSubjectTeacher();
                        ClassRoom classRef = new ClassRoom();
                        classRef.setId(safeClassId);
                        created.setClassRoom(classRef);
                        created.setSubject(subject);
                        return created;
                    });

            // [STEP 2] Cập nhật giáo viên mới và lưu trữ
            assignment.setTeacher(teacher);
            classSubjectTeacherRepository.save(assignment);
        }
    }
}

