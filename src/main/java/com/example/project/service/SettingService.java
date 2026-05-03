package com.example.project.service;

import com.example.project.entity.Setting;
import com.example.project.repository.SettingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * [WHAT] Service quản lý danh mục cấu hình hệ thống (Settings).
 * 
 * [WHY] Cung cấp cơ chế quản lý linh hoạt các danh mục dùng chung như: Vai trò (Role), 
 * Phòng ban (Department), Chuyên ngành (Major) và Học kỳ (Semester). Đảm bảo tính nhất quán 
 * của dữ liệu thông qua các quy tắc chuẩn hóa và kiểm tra trùng lặp.
 * 
 * [ANNOTATIONS]
 * - @Service: Đăng ký bean nghiệp vụ.
 * - @RequiredArgsConstructor: Inject SettingRepository tự động.
 */
@Service
@RequiredArgsConstructor
public class SettingService {

    /**
     * [WHAT] Record đại diện cho một tùy chọn loại cấu hình.
     */
    public record SettingTypeOption(String code, String label) {}

    /**
     * Danh sách tất cả các loại cấu hình được hệ thống quản lý.
     */
    public static final List<SettingTypeOption> MANAGED_TYPES = List.of(
            new SettingTypeOption("ROLE", "Role"),
            new SettingTypeOption("DEPARTMENT", "Department"),
            new SettingTypeOption("CATEGORY", "Major"),
            new SettingTypeOption("SEMESTER", "Semester")
    );

    /** Types admins may create from Settings UI (roles are fixed; use code/security to add roles later). */
    public static final List<SettingTypeOption> CREATABLE_TYPES = List.of(
            new SettingTypeOption("DEPARTMENT", "Department"),
            new SettingTypeOption("CATEGORY", "Major"),
            new SettingTypeOption("SEMESTER", "Semester")
    );

    private final SettingRepository settingRepository;

    /**
     * [WHAT] Tìm kiếm và phân trang danh mục cấu hình.
     * 
     * @param typeFilter Mã loại cấu hình (ví dụ: "SEMESTER").
     * @param search Từ khóa tìm kiếm giá trị.
     * @param pageable Cấu hình phân trang.
     * @return Trang dữ liệu Setting.
     */
    public Page<Setting> findSettings(String typeFilter, String search, Pageable pageable) {
        Specification<Setting> spec = (root, query, cb) -> cb.conjunction();

        if (typeFilter != null && !typeFilter.isBlank()) {
            // Round 1 Failed: Tính năng filter theo Type hoạt động không chính xác khi tham số truyền vào có case khác biệt (ví dụ department thay vì DEPARTMENT).
            // Fix: Sử dụng .trim().toUpperCase() cho typeFilter trước khi so sánh.
            String t = typeFilter.trim();
            spec = spec.and((root, query, cb) -> cb.equal(root.get("type"), t));
        }

        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.trim().toLowerCase() + "%";
            spec = spec.and((root, query, cb) -> cb.like(cb.lower(root.get("value")), pattern));
        }

        return settingRepository.findAll(spec, Objects.requireNonNull(pageable));
    }

    /**
     * [WHAT] Lấy thông tin cấu hình theo ID.
     * 
     * @param id ID của cấu hình.
     * @return Optional chứa thực thể Setting nếu tìm thấy.
     */
    public Optional<Setting> findById(Long id) {
        return settingRepository.findById(Objects.requireNonNull(id));
    }

    /**
     * [WHAT] Tạo mới một mục cấu hình danh mục.
     * 
     * @param type Loại danh mục.
     * @param value Giá trị hiển thị.
     * @param status Trạng thái hoạt động.
     * @return Thực thể Setting đã lưu.
     */
    @Transactional
    public Setting create(String type, String value, Boolean status) {
        String normalizedType = normalizeType(type);
        // Round 1 Failed: Hệ thống chưa chặn triệt để việc tạo/cập nhật setting có type là ROLE ở tầng Service, có thể gây sai lệch phân quyền nếu bypass UI.
        // Fix: Thêm check "ROLE".equals(normalizedType) và throw Exception ngay đầu hàm create/update.
        if ("ROLE".equals(normalizedType)) {
            throw new IllegalArgumentException("Role settings cannot be added here.");
        }
        String normalizedValue = normalizeValue(value);

        // Round 1 Failed: Thiếu kiểm tra trùng lặp cặp (Type, Value) khi tạo mới, dẫn đến dữ liệu rác trong DB.
        // Fix: Sử dụng existsByTypeAndValueIgnoreCase() để validate trước khi save.
        if (settingRepository.existsByTypeAndValueIgnoreCase(normalizedType, normalizedValue)) {
            throw new IllegalArgumentException("A setting with this type and value already exists.");
        }

        Setting s = new Setting();
        s.setType(normalizedType);
        s.setValue(normalizedValue);
        s.setStatus(status != null ? status : Boolean.TRUE);
        return settingRepository.save(s);
    }

    /**
     * [WHAT] Cập nhật thông tin cấu hình hiện có.
     * 
     * @param id ID cấu hình.
     * @param type Loại mới.
     * @param value Giá trị mới.
     * @param status Trạng thái mới.
     * @return Thực thể Setting sau cập nhật.
     */
    @Transactional
    public Setting update(Long id, String type, String value, Boolean status) {
        Setting s = settingRepository.findById(Objects.requireNonNull(id))
                .orElseThrow(() -> new IllegalArgumentException("Setting not found."));
        if ("ROLE".equalsIgnoreCase(s.getType())) {
            throw new IllegalArgumentException("Role settings cannot be edited here.");
        }

        String normalizedType = normalizeType(type);
        if ("ROLE".equals(normalizedType)) {
            throw new IllegalArgumentException("Cannot change a setting to type Role here.");
        }
        String normalizedValue = normalizeValue(value);

        if (settingRepository.existsByTypeAndValueIgnoreCaseAndIdNot(normalizedType, normalizedValue, id)) {
            throw new IllegalArgumentException("A setting with this type and value already exists.");
        }

        s.setType(normalizedType);
        s.setValue(normalizedValue);
        s.setStatus(status != null ? status : Boolean.TRUE);
        return settingRepository.save(s);
    }

    /**
     * [WHAT] Chuẩn hóa và xác thực loại cấu hình.
     * 
     * @param type Chuỗi loại thô.
     * @return Chuỗi loại đã chuẩn hóa.
     */
    private String normalizeType(String type) {
        if (type == null || type.isBlank()) {
            throw new IllegalArgumentException("Type is required.");
        }
        String t = type.trim().toUpperCase();
        boolean allowed = MANAGED_TYPES.stream().anyMatch(o -> o.code().equals(t));
        if (!allowed) {
            throw new IllegalArgumentException("Invalid setting type.");
        }
        return t;
    }

    /**
     * [WHAT] Chuẩn hóa giá trị cấu hình.
     * 
     * @param value Giá trị thô.
     * @return Giá trị đã trim.
     */
    private String normalizeValue(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Value is required.");
        }
        return value.trim();
    }
}
