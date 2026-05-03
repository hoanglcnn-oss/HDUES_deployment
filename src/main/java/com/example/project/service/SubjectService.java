package com.example.project.service;

import com.example.project.entity.ClassRoom;
import com.example.project.entity.Subject;
import com.example.project.repository.ClassRoomRepository;
import com.example.project.repository.SubjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Locale;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * [WHAT] Service quản lý danh mục Môn học (Subject).
 * 
 * [WHY] Chịu trách nhiệm lưu trữ thông tin giáo trình cốt lõi của hệ thống, 
 * kiểm soát mã môn học và quản lý các ràng buộc khi môn học được gán vào các lớp cụ thể.
 * 
 * [ANNOTATIONS]
 * - @Service: Đăng ký bean nghiệp vụ.
 * - @RequiredArgsConstructor: Inject SubjectRepository và ClassRoomRepository tự động.
 */
@Service
@RequiredArgsConstructor
public class SubjectService {
    private static final int DELETE_REFERENCE_PREVIEW_LIMIT = 3;

    private final SubjectRepository subjectRepository;
    private final ClassRoomRepository classRoomRepository;

    /**
     * [WHAT] Lấy danh sách môn học có tìm kiếm và phân trang.
     * 
     * @param search Từ khóa tìm kiếm.
     * @param pageable Cấu hình phân trang.
     * @return Trang dữ liệu môn học.
     */
    public Page<Subject> getAllSubjects(String search, Pageable pageable) {
        return getAllSubjects(search, null, pageable);
    }

    /**
     * [WHAT] Lấy danh sách môn học với các tiêu chí lọc nâng cao.
     * 
     * @param search Từ khóa tìm kiếm (Mã môn hoặc Tên môn).
     * @param status (Tùy chọn) Trạng thái môn học.
     * @param pageable Cấu hình phân trang.
     * @return Trang dữ liệu môn học.
     */
    public Page<Subject> getAllSubjects(String search, Boolean status, Pageable pageable) {
        Pageable safePageable = Objects.requireNonNull(pageable, "pageable must not be null");

        boolean hasSearch = search != null && !search.isEmpty();
        boolean hasStatus = status != null;

        if (!hasSearch && !hasStatus) {
            return subjectRepository.findAll(safePageable);
        }

        // Fetch all matching search first, then filter by status in memory
        Page<Subject> basePage;
        if (hasSearch) {
            // Round 1 Failed: ITSJ01 - Search only filtered by Name, ignoring Subject Code.
            // Fix: Updated to use findByCodeContainingIgnoreCaseOrNameContainingIgnoreCase for dual-field search.
            basePage = subjectRepository.findByCodeContainingIgnoreCaseOrNameContainingIgnoreCase(search.trim(), search.trim(), safePageable);
        } else {
            basePage = subjectRepository.findAll(safePageable);
        }

        if (!hasStatus) {
            return basePage;
        }

        // Filter in-memory if status filter is active
        var filtered = basePage.getContent().stream()
                .filter(s -> status.equals(s.getStatus()))
                .toList();
        return new org.springframework.data.domain.PageImpl<>(filtered, safePageable, filtered.size());
    }

    /**
     * [WHAT] Lấy thông tin môn học theo ID.
     * 
     * @param id ID của môn học.
     * @return Optional chứa thực thể Subject nếu tìm thấy.
     */
    public Optional<Subject> getSubjectById(Long id) {
        return subjectRepository.findById(Objects.requireNonNull(id, "id must not be null"));
    }

    /**
     * Subjects shown when assigning to a class: all active subjects, plus inactive subjects
     * already linked to the class (so staff can remove them on edit).
     * 
     * @param classRoom Thực thể lớp học hiện tại.
     * @return Danh sách môn học hiển thị trên form.
     */
    public List<Subject> getSubjectsForClassAssignmentForm(ClassRoom classRoom) {
        List<Subject> active = subjectRepository.findByStatusTrueOrderByCodeAsc();
        if (classRoom == null || classRoom.getSubjects() == null || classRoom.getSubjects().isEmpty()) {
            return active;
        }
        Set<Long> seen = active.stream()
                .map(Subject::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(HashSet::new));
        List<Subject> merged = new ArrayList<>(active);
        for (Subject linked : classRoom.getSubjects()) {
            if (linked == null || linked.getId() == null || seen.contains(linked.getId())) {
                continue;
            }
            subjectRepository.findById(linked.getId()).ifPresent(full -> {
                if (!Boolean.TRUE.equals(full.getStatus()) && !seen.contains(full.getId())) {
                    merged.add(full);
                    seen.add(full.getId());
                }
            });
        }
        merged.sort(Comparator.comparing(s -> s.getCode() == null ? "" : s.getCode(), String.CASE_INSENSITIVE_ORDER));
        return merged;
    }

    /**
     * [WHAT] Lưu thông tin môn học (tạo mới hoặc cập nhật).
     * 
     * @param subject Thực thể môn học cần lưu.
     * @return Thực thể Subject đã lưu.
     */
    @Transactional
    public Subject saveSubject(Subject subject) {
        normalizeSubject(subject);

        boolean duplicatedCode = subject.getId() == null
                ? subjectRepository.existsByCodeIgnoreCase(subject.getCode())
                : subjectRepository.existsByCodeIgnoreCaseAndIdNot(subject.getCode(), subject.getId());

        if (duplicatedCode) {
            throw new IllegalArgumentException("Subject ID already exists.");
        }

        if (subject.getId() == null) {
            return subjectRepository.save(subject);
        }

        // Form binding does not include lessons (or major / display fields). Saving that graph as-is would
        // clear lessons and trigger orphanRemoval deletes → FK errors (e.g. assignment.lesson_id).
        Subject existing = subjectRepository.findById(subject.getId())
                .orElseThrow(() -> new IllegalArgumentException("Subject not found."));
        existing.setCode(subject.getCode());
        existing.setName(subject.getName());
        existing.setDescription(subject.getDescription());
        existing.setStatus(subject.getStatus());
        return subjectRepository.save(existing);
    }

    /**
     * [WHAT] Xóa một môn học khỏi hệ thống.
     * 
     * @param id ID môn học cần xóa.
     * @throws IllegalStateException Nếu môn học vẫn đang được gán cho lớp.
     */
    @Transactional
    public void deleteSubject(Long id) {
        Long subjectId = Objects.requireNonNull(id, "id must not be null");
        long linkedClassCount = classRoomRepository.countBySubjects_Id(subjectId);

        // Round 1 Failed: ITSJ06 - System allowed deleting subjects assigned to classes, causing Foreign Key errors.
        // Fix: Added check for linkedClassCount and throw IllegalStateException to prevent deletion.
        if (linkedClassCount > 0) {
            String linkedClasses = classRoomRepository.findClassCodesBySubjectId(subjectId)
                    .stream()
                    .limit(DELETE_REFERENCE_PREVIEW_LIMIT)
                    .collect(Collectors.joining(", "));

            String message = linkedClassCount == 1
                    ? "Cannot delete this subject because it is currently assigned to class " + linkedClasses + ". Remove it from that class first."
                    : "Cannot delete this subject because it is currently assigned to " + linkedClassCount
                    + " classes"
                    + (linkedClasses.isBlank() ? "" : " (" + linkedClasses + (linkedClassCount > DELETE_REFERENCE_PREVIEW_LIMIT ? ", ..." : "") + ")")
                    + ". Remove it from those classes first.";

            throw new IllegalStateException(message);
        }

        subjectRepository.deleteById(subjectId);
    }

    /**
     * [WHAT] Chuẩn hóa dữ liệu môn học.
     * @param subject Thực thể môn học.
     */
    private void normalizeSubject(Subject subject) {
        if (subject.getCode() != null) {
            subject.setCode(subject.getCode().trim().toUpperCase(Locale.ROOT));
        }

        if (subject.getName() != null) {
            subject.setName(subject.getName().trim());
        }

        if (subject.getDescription() != null) {
            subject.setDescription(subject.getDescription().trim());
        }
    }
}
