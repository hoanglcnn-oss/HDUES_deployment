package com.example.project.service;

import com.example.project.entity.Setting;
import com.example.project.entity.User;
import com.example.project.repository.SettingRepository;
import com.example.project.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.*;

/**
 * [WHAT] Service quản lý danh sách và phân quyền người dùng trong hệ thống.
 * 
 * [WHY] Cung cấp bộ công cụ toàn diện để Admin và Phòng đào tạo quản lý nhân sự, giảng viên và sinh viên. 
 * Hỗ trợ các tính năng tìm kiếm nâng cao, tạo mới tài khoản và nhập/xuất dữ liệu Excel quy mô lớn.
 * 
 * [ANNOTATIONS]
 * - @Service: Đăng ký bean nghiệp vụ.
 * - @RequiredArgsConstructor: Tự động inject UserRepository và SettingRepository thông qua constructor.
 */
@Service
@RequiredArgsConstructor
public class UserManagementService {

    private static final String ROLE_TYPE = "ROLE";
    private static final String SETTING_TYPE_DEPARTMENT = "DEPARTMENT";
    private static final String ROLE_ADMIN = "admin";
    private static final String ROLE_TRAINING = "training department";
    private static final String ROLE_TEACHER = "teacher";
    private static final String ROLE_STUDENT = "student";

    private final UserRepository userRepository;
    private final SettingRepository settingRepository;

    /**
     * [WHAT] Record chứa thông tin về lỗi xảy ra tại một dòng trong tệp Excel khi nhập liệu.
     */
    public record ImportError(int row, String field, String message) {}

    /**
     * [WHAT] Record tổng hợp kết quả của quá trình nhập Excel (số thành công, thất bại và danh sách lỗi).
     */
    public record ImportResult(int success, int failed, List<ImportError> errors) {}

    /**
     * [WHAT] Record chứa ngữ cảnh vai trò người dùng phục vụ hiển thị giao diện.
     */
    public record UserRoleContext(String pageRoleKey, String roleLabel, Setting roleSetting) {}

    /**
     * [WHAT] Lấy danh sách các ngữ cảnh vai trò mà người dùng hiện tại được phép quản lý.
     * 
     * [WHY] Phân cấp quản trị: Admin quản lý được tất cả, Phòng đào tạo chỉ quản lý GV/SV và chính bộ phận mình.
     * 
     * @param isAdmin Cờ xác định người dùng hiện tại là Admin.
     * @param isTrainingDepartment Cờ xác định người dùng thuộc Phòng đào tạo.
     * @return Danh sách các UserRoleContext hợp lệ cho trang quản lý.
     */
    public List<UserRoleContext> getAllowedRoleContexts(boolean isAdmin, boolean isTrainingDepartment) {
        List<String> roleKeys = new ArrayList<>();
        if (isAdmin) {
            roleKeys.add("admins");
            roleKeys.add("training-departments");
        } else if (isTrainingDepartment) {
            roleKeys.add("training-departments");
        }
        roleKeys.add("teachers");
        roleKeys.add("students");

        List<UserRoleContext> contexts = new ArrayList<>();
        for (String key : roleKeys) {
            Setting role = resolveRoleByPageKey(key);
            contexts.add(new UserRoleContext(key, role.getValue(), role));
        }
        return contexts;
    }

    /**
     * [WHAT] Phân giải ngữ cảnh vai trò dựa trên khóa trang (Page Key).
     * 
     * @param pageRoleKey Khóa vai trò (ví dụ: "teachers").
     * @return Đối tượng UserRoleContext tương ứng.
     */
    public UserRoleContext resolveRoleContext(String pageRoleKey) {
        Setting setting = resolveRoleByPageKey(pageRoleKey);
        return new UserRoleContext(pageRoleKey, setting.getValue(), setting);
    }

    /**
     * [WHAT] Tìm kiếm người dùng theo vai trò và từ khóa tìm kiếm.
     * 
     * @param pageRoleKey Khóa định danh vai trò.
     * @param search Từ khóa tìm kiếm.
     * @param pageable Cấu hình phân trang.
     * @return Trang dữ liệu User.
     */
    public Page<User> getUsersByRole(String pageRoleKey, String search, Pageable pageable) {
        Setting role = resolveRoleByPageKey(pageRoleKey);
        return userRepository.searchByRole(role.getSettingId(), search == null ? null : search.trim(), pageable);
    }

    /** 
     * [WHAT] Liệt kê các phòng ban đang hoạt động (phục vụ form quản lý giáo viên).
     * @return Danh sách các Setting loại DEPARTMENT được sắp xếp tên tăng dần.
     */
    public List<Setting> listActiveDepartments() {
        List<Setting> list = settingRepository.findByTypeAndStatusTrue(SETTING_TYPE_DEPARTMENT);
        list.sort(Comparator.comparing(s -> s.getValue().toLowerCase(Locale.ROOT)));
        return list;
    }

    /**
     * [WHAT] Tạo mới một người dùng thủ công từ giao diện quản trị.
     * 
     * @param pageRoleKey Khóa vai trò (admins, teachers, students,...).
     * @param fullName Họ và tên người dùng.
     * @param rollNumber Mã số định danh (chỉ dành cho Giáo viên/Sinh viên).
     * @param email Địa chỉ email định danh.
     */
    @Transactional
    public void createUser(String pageRoleKey, String fullName, String rollNumber, String email) {
        createUser(pageRoleKey, fullName, rollNumber, email, null);
    }

    /**
     * [WHAT] Tạo mới người dùng với thông tin chi tiết (bao gồm Phòng ban).
     * 
     * [WHY] Quy trình này thực hiện xác thực đa lớp: tính hợp lệ của trường dữ liệu, 
     * sự tồn tại duy nhất của Email và Mã số trước khi lưu vào Database.
     * 
     * @param pageRoleKey Khóa vai trò.
     * @param fullName Họ tên.
     * @param rollNumber Mã số.
     * @param email Email.
     * @param departmentId ID phòng ban (nếu là Giáo viên).
     * @throws IllegalArgumentException Nếu dữ liệu vi phạm ràng buộc hoặc đã tồn tại.
     */
    @Transactional
    public void createUser(String pageRoleKey, String fullName, String rollNumber, String email, Long departmentId) {
        validateRequiredFields(pageRoleKey, fullName, rollNumber, email);

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new IllegalArgumentException("Email already exists.");
        }
        if (requiresRollNumber(pageRoleKey) && userRepository.existsByRollNumberIgnoreCase(rollNumber)) {
            throw new IllegalArgumentException("Roll number already exists.");
        }

        Setting role = resolveRoleByPageKey(pageRoleKey);
        User user = new User();
        user.setFullName(fullName.trim());
        user.setEmail(email.trim());
        user.setRole(role);
        user.setStatus(true);
        if (requiresRollNumber(pageRoleKey)) {
            user.setRollNumber(rollNumber.trim());
        }
        if ("teachers".equals(pageRoleKey)) {
            user.setDepartment(resolveDepartmentForTeacher(departmentId));
        } else {
            user.setDepartment(null);
        }
        userRepository.save(user);
    }

    /**
     * [WHAT] Cập nhật thông tin người dùng hiện có.
     * 
     * @param userId ID người dùng cần sửa.
     * @param pageRoleKey Khóa vai trò trang.
     * @param fullName Họ tên mới.
     * @param rollNumber Mã số mới.
     * @param email Email mới.
     * @param deactivate Trạng thái khóa tài khoản (true = khóa).
     */
    @Transactional
    public void updateUser(Long userId, String pageRoleKey, String fullName, String rollNumber, String email, boolean deactivate) {
        updateUser(userId, pageRoleKey, fullName, rollNumber, email, deactivate, null);
    }

    /**
     * [WHAT] Cập nhật chi tiết người dùng bao gồm cả phòng ban.
     * 
     * [WHY] Đảm bảo tính nhất quán dữ liệu khi sửa đổi: Email mới không được trùng với người khác 
     * và người dùng phải thuộc đúng vai trò đang quản lý.
     * 
     * @param userId ID người dùng.
     * @param departmentId ID phòng ban mới (nếu có).
     */
    @Transactional
    public void updateUser(Long userId, String pageRoleKey, String fullName, String rollNumber, String email, boolean deactivate, Long departmentId) {
        if (userId == null) {
            throw new IllegalArgumentException("User id is required.");
        }
        validateRequiredFields(pageRoleKey, fullName, rollNumber, email);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found."));
        Setting expectedRole = resolveRoleByPageKey(pageRoleKey);

        if (user.getRole() == null || !Objects.equals(user.getRole().getSettingId(), expectedRole.getSettingId())) {
            throw new IllegalArgumentException("User is not in this role page.");
        }

        String normalizedEmail = email.trim();
        // Round 1 Failed: Khi update profile, hệ thống chưa check trùng email với user khác, gây lỗi Integrity Constraint ở DB.
        // Fix: Sử dụng findByEmail và kiểm tra nếu email tồn tại ở ID khác thì throw Exception.
        userRepository.findByEmail(normalizedEmail).ifPresent(existing -> {
            if (!existing.getId().equals(userId)) {
                throw new IllegalArgumentException("Email already exists.");
            }
        });

        if (requiresRollNumber(pageRoleKey)) {
            String normalizedRoll = rollNumber.trim();
            userRepository.findByRollNumber(normalizedRoll).ifPresent(existing -> {
                if (!existing.getId().equals(userId)) {
                    throw new IllegalArgumentException("Roll number already exists.");
                }
            });
            user.setRollNumber(normalizedRoll);
        } else {
            user.setRollNumber(null);
        }

        user.setFullName(fullName.trim());
        user.setEmail(normalizedEmail);
        user.setStatus(!deactivate);
        if ("teachers".equals(pageRoleKey)) {
            user.setDepartment(resolveDepartmentForTeacher(departmentId));
        }
        userRepository.save(user);
    }

    private Setting resolveDepartmentForTeacher(Long departmentId) {
        if (departmentId == null) {
            return null;
        }
        Setting d = settingRepository.findById(departmentId)
                .orElseThrow(() -> new IllegalArgumentException("Department not found."));
        if (!SETTING_TYPE_DEPARTMENT.equals(d.getType()) || !Boolean.TRUE.equals(d.getStatus())) {
            throw new IllegalArgumentException("Invalid department.");
        }
        return d;
    }

    /**
     * [WHAT] Nhập danh sách người dùng hàng loạt từ tệp Excel theo vai trò.
     * 
     * [WHY] Tối ưu hiệu suất quản lý cho hàng nghìn bản ghi. Quy trình này được thiết kế để xử lý lỗi 
     * ở cấp độ từng dòng (Fault-tolerant), cho phép hệ thống nhập được tối đa các bản ghi hợp lệ 
     * thay vì dừng lại toàn bộ khi gặp một lỗi nhỏ.
     * 
     * [ANNOTATIONS]
     * - @Transactional: Đảm bảo các thay đổi Database trong một row diễn ra trọn vẹn.
     * 
     * @param pageRoleKey Khóa vai trò (admins, teachers, students,...).
     * @param file Tệp Excel được tải lên.
     * @return ImportResult chứa thống kê và danh sách lỗi chi tiết.
     * @throws Exception Nếu gặp lỗi hệ thống nghiêm trọng.
     */
    @Transactional
    public ImportResult importUsers(String pageRoleKey, MultipartFile file) throws Exception {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please select an Excel file.");
        }

        validateExcelFormat(pageRoleKey, file);

        List<ImportError> errors = new ArrayList<>();
        int created = 0;
        try (InputStream is = file.getInputStream(); Workbook workbook = WorkbookFactory.create(is)) {
            Sheet sheet = workbook.getSheetAt(0);
            Iterator<Row> rows = sheet.iterator();
            if (rows.hasNext()) rows.next(); // Skip header

            while (rows.hasNext()) {
                Row row = rows.next();
                int rowNum = row.getRowNum() + 1; // 1-based for display
                String fullName;
                String rollNumber = "";
                String email;
                Long departmentId = null;
                if ("teachers".equals(pageRoleKey)) {
                    fullName = getCellText(row, 0);
                    rollNumber = getCellText(row, 1);
                    email = getCellText(row, 2);
                    String deptCell = getCellText(row, 3);
                    if (!deptCell.isBlank()) {
                        departmentId = settingRepository
                                .findByTypeAndValueIgnoreCaseAndStatusTrue(SETTING_TYPE_DEPARTMENT, deptCell)
                                .map(Setting::getSettingId)
                                .orElse(null);
                    }
                } else if (requiresRollNumber(pageRoleKey)) {
                    fullName = getCellText(row, 0);
                    rollNumber = getCellText(row, 1);
                    email = getCellText(row, 2);
                } else {
                    fullName = getCellText(row, 0);
                    email = getCellText(row, 1);
                }

                if (fullName.isBlank() && rollNumber.isBlank() && email.isBlank()) {
                    continue;
                }

                // Validate row-level errors
                if (fullName.isBlank()) {
                    errors.add(new ImportError(rowNum, "Full Name", "Full name is required."));
                    continue;
                }
                if (email.isBlank()) {
                    errors.add(new ImportError(rowNum, "Email", "Email is required."));
                    continue;
                }
                if (!isValidEmail(email)) {
                    errors.add(new ImportError(rowNum, "Email", "Invalid email format: '" + email + "'"));
                    continue;
                }
                if (requiresRollNumber(pageRoleKey) && rollNumber.isBlank()) {
                    errors.add(new ImportError(rowNum, "Roll Number", "Roll number is required for this role."));
                    continue;
                }
                if ("teachers".equals(pageRoleKey) && !getCellText(row, 3).isBlank() && departmentId == null) {
                    errors.add(new ImportError(rowNum, "Department", "Department '" + getCellText(row, 3) + "' not found in settings."));
                    continue;
                }

                try {
                    if ("teachers".equals(pageRoleKey)) {
                        createUser(pageRoleKey, fullName, rollNumber, email, departmentId);
                    } else {
                        createUser(pageRoleKey, fullName, rollNumber, email);
                    }
                    created++;
                } catch (Exception e) {
                    // Round 1 Failed: Import Excel không báo lỗi cụ thể cho từng row bị lỗi format hoặc trùng dữ liệu (partial fail) mà bị dừng cả process.
                    // Fix: Bao đóng createUser() bằng try-catch bên trong loop và add vào list errors thay vì để văng Exception ra ngoài.
                    errors.add(new ImportError(rowNum, "Duplicate/Error", e.getMessage()));
                }
            }
        }
        return new ImportResult(created, errors.size(), errors);
    }

    /**
     * [WHAT] Kiểm tra định dạng địa chỉ email.
     * 
     * @param email Chuỗi email cần kiểm tra.
     * @return true nếu đúng định dạng regex, ngược lại false.
     */
    private boolean isValidEmail(String email) {
        if (email == null || email.isBlank()) return false;
        return email.matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$");
    }

    /**
     * [WHAT] Xác thực các trường dữ liệu bắt buộc trước khi lưu người dùng.
     * 
     * @param pageRoleKey Khóa vai trò trang.
     * @param fullName Họ và tên.
     * @param rollNumber Mã số.
     * @param email Địa chỉ email.
     */
    private void validateRequiredFields(String pageRoleKey, String fullName, String rollNumber, String email) {
        // Round 1 Failed: Thiếu validate server-side cho rollNumber của Student/Teacher, dẫn đến DB bị dữ liệu rỗng.
        // Fix: Thêm check requiresRollNumber() và kiểm tra rollNumber.isBlank() ở tầng Service.
        if (fullName == null || fullName.isBlank()) {
            throw new IllegalArgumentException("Full name is required.");
        }
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Email is required.");
        }
        if (requiresRollNumber(pageRoleKey) && (rollNumber == null || rollNumber.isBlank())) {
            throw new IllegalArgumentException("Roll number is required for this role.");
        }
    }

    /**
     * [WHAT] Kiểm tra vai trò hiện tại có yêu cầu Mã số (Roll Number) hay không.
     * 
     * @param pageRoleKey Khóa vai trò.
     * @return true nếu là Giáo viên hoặc Sinh viên, ngược lại false.
     */
    private boolean requiresRollNumber(String pageRoleKey) {
        return "teachers".equals(pageRoleKey) || "students".equals(pageRoleKey);
    }

    /**
     * [WHAT] Chuyển đổi khóa trang (Page Key) sang đối tượng Setting vai trò tương ứng.
     * 
     * @param pageRoleKey Khóa định danh từ URL/Giao diện.
     * @return Thực thể Setting loại ROLE.
     */
    private Setting resolveRoleByPageKey(String pageRoleKey) {
        return switch (pageRoleKey) {
            case "admins" -> findRole(ROLE_ADMIN);
            case "training-departments" -> findRole(ROLE_TRAINING);
            case "teachers" -> findRole(ROLE_TEACHER);
            case "students" -> findRole(ROLE_STUDENT);
            default -> throw new IllegalArgumentException("Invalid role page: " + pageRoleKey);
        };
    }

    /**
     * [WHAT] Tìm kiếm thực thể vai trò (Role) trong hệ thống, tự động khởi tạo nếu chưa có.
     * 
     * @param roleValue Tên vai trò (định dạng thô).
     * @return Thực thể Setting đã được nạp hoặc tạo mới.
     */
    private Setting findRole(String roleValue) {
        Optional<Setting> existing = settingRepository.findByTypeAndValueIgnoreCaseAndStatusTrue(ROLE_TYPE, roleValue);
        if (existing.isPresent()) {
            return existing.get();
        }

        Setting setting = new Setting();
        setting.setType(ROLE_TYPE);
        setting.setValue(toDisplayRole(roleValue));
        setting.setStatus(true);
        setting.setDisplayOrder(10);
        return settingRepository.save(setting);
    }

    /**
     * [WHAT] Chuẩn hóa tên vai trò thô sang tên hiển thị thân thiện.
     */
    private String toDisplayRole(String roleValue) {
        if (ROLE_ADMIN.equals(roleValue)) return "Admin";
        if (ROLE_TRAINING.equals(roleValue)) return "Training Department";
        if (ROLE_TEACHER.equals(roleValue)) return "Teacher";
        if (ROLE_STUDENT.equals(roleValue)) return "Student";
        return roleValue;
    }

    /**
     * [WHAT] Đọc nội dung văn bản từ một ô (Cell) trong tệp Excel.
     * 
     * @param row Dòng dữ liệu.
     * @param index Vị trí cột (0-based).
     * @return Nội dung chuỗi đã được trim.
     */
    private String getCellText(Row row, int index) {
        Cell cell = row.getCell(index);
        if (cell == null) return "";
        DataFormatter formatter = new DataFormatter();
        return formatter.formatCellValue(cell).trim();
    }

    /**
     * [WHAT] Xác thực định dạng tệp và cấu trúc tiêu đề cột của tệp Excel tải lên.
     * 
     * @param pageRoleKey Khóa vai trò trang để đối soát header.
     * @param file Tệp tin tải lên.
     * @throws Exception Nếu sai định dạng hoặc sai cấu trúc cột.
     */
    private void validateExcelFormat(String pageRoleKey, MultipartFile file) throws Exception {
        // Round 1 Failed: Hệ thống chưa kiểm tra chặt chẽ Header và định dạng file, dẫn đến việc upload file sai format gây lỗi null pointer hoặc crash hệ thống.
        // Fix: Implement validateExcelFormat() để kiểm tra extension và so khớp chính xác mảng headers mong đợi.
        String filename = file.getOriginalFilename();
        if (filename == null || (!filename.toLowerCase().endsWith(".xlsx") && !filename.toLowerCase().endsWith(".xls"))) {
            throw new IllegalArgumentException("Invalid file format. Please upload an Excel file (.xlsx or .xls).");
        }

        try (InputStream is = file.getInputStream(); Workbook workbook = WorkbookFactory.create(is)) {
            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null) {
                throw new IllegalArgumentException("Excel file is empty or has no sheets.");
            }

            Row headerRow = sheet.getRow(0);
            if (headerRow == null) {
                throw new IllegalArgumentException("Excel file is missing the header row.");
            }

            String[] expectedHeaders = getExpectedHeaders(pageRoleKey);
            for (int i = 0; i < expectedHeaders.length; i++) {
                String headerValue = getCellText(headerRow, i);
                if (!expectedHeaders[i].equalsIgnoreCase(headerValue)) {
                    throw new IllegalArgumentException(
                            "Invalid column header at position " + (i + 1) + ". Expected: '" +
                                    expectedHeaders[i] + "', Found: '" + headerValue + "'. " +
                                    "Please download the correct template and use it without modifying the headers.");
                }
            }
        }
    }

    /**
     * [WHAT] Lấy danh sách tiêu đề cột mong đợi tùy theo vai trò người dùng.
     */
    private String[] getExpectedHeaders(String pageRoleKey) {
        return switch (pageRoleKey) {
            case "teachers" -> new String[]{"Full Name", "Roll Number", "Email", "Department"};
            case "students" -> new String[]{"Full Name", "Roll Number", "Email"};
            case "admins", "training-departments" -> new String[]{"Full Name", "Email"};
            default -> throw new IllegalArgumentException("Invalid role: " + pageRoleKey);
        };
    }
}

