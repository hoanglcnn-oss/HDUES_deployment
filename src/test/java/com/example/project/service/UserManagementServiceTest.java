package com.example.project.service;

import com.example.project.entity.Setting;
import com.example.project.entity.User;
import com.example.project.repository.SettingRepository;
import com.example.project.repository.UserRepository;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for UserManagementService.
 * Covers: importUsers (IMPUSER01–IMPUSER12)
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserManagementServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private SettingRepository settingRepository;

    @InjectMocks
    private UserManagementService service;

    // --- Fixtures ---
    private Setting roleTeacher, roleStudent, roleAdmin, dept1, dept2;

    @BeforeEach
    void setUp() {
        // Setup roles
        roleTeacher = new Setting();
        roleTeacher.setSettingId(1L);
        roleTeacher.setType("ROLE");
        roleTeacher.setValue("teacher");

        roleStudent = new Setting();
        roleStudent.setSettingId(2L);
        roleStudent.setType("ROLE");
        roleStudent.setValue("student");

        roleAdmin = new Setting();
        roleAdmin.setSettingId(3L);
        roleAdmin.setType("ROLE");
        roleAdmin.setValue("admin");

        // Setup departments
        dept1 = new Setting();
        dept1.setSettingId(10L);
        dept1.setType("DEPARTMENT");
        dept1.setValue("Computer Science");
        dept1.setStatus(true);

        dept2 = new Setting();
        dept2.setSettingId(11L);
        dept2.setType("DEPARTMENT");
        dept2.setValue("Mathematics");
        dept2.setStatus(true);
    }

    // ========================================================================
    // importUsers Tests (IMPUSER01–IMPUSER12)
    // ========================================================================

    @Nested
    @DisplayName("importUsers")
    class ImportUsersTests {

        /**
         * Creates Excel file with given data.
         * Note: First row is treated as header and skipped by the import logic.
         */
        private MultipartFile createExcelFile(String[][] data) throws Exception {
            try (Workbook wb = new XSSFWorkbook()) {
                Sheet sheet = wb.createSheet("Users");
                for (int i = 0; i < data.length; i++) {
                    Row row = sheet.createRow(i);
                    for (int j = 0; j < data[i].length; j++) {
                        Cell cell = row.createCell(j, CellType.STRING);
                        cell.setCellValue(data[i][j]);
                    }
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                wb.write(out);
                byte[] bytes = out.toByteArray();

                MultipartFile mockFile = mock(MultipartFile.class);
                when(mockFile.getInputStream()).thenAnswer(inv -> new ByteArrayInputStream(bytes));
                when(mockFile.isEmpty()).thenReturn(false);
                when(mockFile.getOriginalFilename()).thenReturn("import.xlsx");
                return mockFile;
            }
        }

        // IMPUSER01: Import students successfully (normal)
        @Test
        @DisplayName("IMPUSER01 - should create 2 students from valid Excel file")
        void importUsers_validStudentFile_createsStudents() throws Exception {
            // given - Row 0: header (skipped), Rows 1-2: data
            String[][] data = {
                    {"Full Name", "Roll Number", "Email"}, // header (skipped)
                    {"Alice", "SV001", "alice@example.com"},  // data row 1
                    {"Bob", "SV002", "bob@example.com"}       // data row 2
            };
            MultipartFile file = createExcelFile(data);

            when(settingRepository.findByTypeAndValueIgnoreCaseAndStatusTrue("ROLE", "student"))
                    .thenReturn(Optional.of(roleStudent));
            when(userRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
            when(userRepository.existsByRollNumberIgnoreCase(anyString())).thenReturn(false);
            when(userRepository.save(any(User.class))).thenAnswer(inv -> {
                User u = inv.getArgument(0);
                u.setId(1L);
                return u;
            });

            // when
            var result = service.importUsers("students", file);

            // then - 2 students created
            assertThat(result.success()).isEqualTo(2);
            assertThat(result.errors()).isEmpty();
            verify(userRepository, times(2)).save(any(User.class));
        }

        // IMPUSER02: Import teachers with department (normal)
        @Test
        @DisplayName("IMPUSER02 - should create teacher with department from valid Excel file")
        void importUsers_validTeacherFile_createsTeachersWithDepartment() throws Exception {
            // given - Row 0: header (skipped), Row 1: data
            String[][] data = {
                    {"Full Name", "Roll Number", "Email", "Department"}, // header (skipped)
                    {"Dr. Smith", "T001", "smith@example.com", "Computer Science"} // data
            };
            MultipartFile file = createExcelFile(data);

            when(settingRepository.findByTypeAndValueIgnoreCaseAndStatusTrue("ROLE", "teacher"))
                    .thenReturn(Optional.of(roleTeacher));
            // Mock for department lookup in importUsers
            when(settingRepository.findByTypeAndValueIgnoreCaseAndStatusTrue("DEPARTMENT", "Computer Science"))
                    .thenReturn(Optional.of(dept1));
            // Mock for department lookup in resolveDepartmentForTeacher
            when(settingRepository.findById(10L)).thenReturn(Optional.of(dept1));
            when(userRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
            when(userRepository.existsByRollNumberIgnoreCase(anyString())).thenReturn(false);
            when(userRepository.save(any(User.class))).thenAnswer(inv -> {
                User u = inv.getArgument(0);
                u.setId(1L);
                return u;
            });

            // when
            var result = service.importUsers("teachers", file);

            // then - 1 teacher created with department
            assertThat(result.success()).isEqualTo(1);
            assertThat(result.errors()).isEmpty();
            ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
            verify(userRepository).save(captor.capture());
            assertThat(captor.getValue().getDepartment()).isEqualTo(dept1);
        }

        // IMPUSER03: Import with duplicate email (skip)
        @Test
        @DisplayName("IMPUSER03 - should skip row when email already exists")
        void importUsers_duplicateEmail_skipsRow() throws Exception {
            // given - Row 0: header (skipped), Row 1: data with duplicate email
            String[][] data = {
                    {"Full Name", "Roll Number", "Email"}, // header
                    {"Alice", "SV001", "alice@example.com"}  // data - duplicate email
            };
            MultipartFile file = createExcelFile(data);

            when(settingRepository.findByTypeAndValueIgnoreCaseAndStatusTrue("ROLE", "student"))
                    .thenReturn(Optional.of(roleStudent));
            // This is called when processing the row
            when(userRepository.existsByEmailIgnoreCase("alice@example.com")).thenReturn(true);

            // when
            var result = service.importUsers("students", file);

            // then - skipped due to duplicate email
            assertThat(result.success()).isEqualTo(0);
            assertThat(result.failed()).isEqualTo(1);
            assertThat(result.errors()).hasSize(1);
            assertThat(result.errors().get(0).message()).contains("already exists");
            verify(userRepository, never()).save(any(User.class));
        }

        // IMPUSER04: Import with duplicate roll number (skip)
        @Test
        @DisplayName("IMPUSER04 - should skip row when roll number already exists")
        void importUsers_duplicateRollNumber_skipsRow() throws Exception {
            // given - Row 0: header (skipped), Row 1: data with duplicate roll number
            String[][] data = {
                    {"Full Name", "Roll Number", "Email"}, // header
                    {"Alice", "SV001", "alice@example.com"}  // data - duplicate roll
            };
            MultipartFile file = createExcelFile(data);

            when(settingRepository.findByTypeAndValueIgnoreCaseAndStatusTrue("ROLE", "student"))
                    .thenReturn(Optional.of(roleStudent));
            when(userRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
            // This is called after email check passes
            when(userRepository.existsByRollNumberIgnoreCase("SV001")).thenReturn(true);

            // when
            var result = service.importUsers("students", file);

            // then - skipped due to duplicate roll number
            assertThat(result.success()).isEqualTo(0);
            assertThat(result.failed()).isEqualTo(1);
            assertThat(result.errors()).hasSize(1);
            assertThat(result.errors().get(0).message()).contains("already exists");
            verify(userRepository, never()).save(any(User.class));
        }

        // IMPUSER05: Empty file (abnormal)
        @Test
        @DisplayName("IMPUSER05 - should throw IllegalArgumentException when file is empty")
        void importUsers_emptyFile_throwsIllegalArgumentException() {
            // given
            MultipartFile mockFile = mock(MultipartFile.class);
            when(mockFile.isEmpty()).thenReturn(true);

            // when / then
            assertThatThrownBy(() -> service.importUsers("students", mockFile))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Excel file");
        }

        // IMPUSER06: null file (abnormal)
        @Test
        @DisplayName("IMPUSER06 - should throw IllegalArgumentException when file is null")
        void importUsers_nullFile_throwsIllegalArgumentException() {
            // when / then
            assertThatThrownBy(() -> service.importUsers("students", null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Excel file");
        }

        // IMPUSER07: Header only (boundary)
        @Test
        @DisplayName("IMPUSER07 - should return 0 when only header row exists")
        void importUsers_headerOnly_returnsZero() throws Exception {
            // given - only 1 row (treated as header, skipped, no data rows)
            String[][] data = {
                    {"Full Name", "Roll Number", "Email"} // only header
            };
            MultipartFile file = createExcelFile(data);

            // when
            var result = service.importUsers("students", file);

            // then - no data rows to process
            assertThat(result.success()).isEqualTo(0);
            assertThat(result.errors()).isEmpty();
            verify(userRepository, never()).save(any(User.class));
        }

        // IMPUSER08: Department not found for teacher (reports error, does not create)
        @Test
        @DisplayName("IMPUSER08 - should report error when department not found")
        void importUsers_departmentNotFound_reportsError() throws Exception {
            // given - Row 0: header, Row 1: data with invalid department
            String[][] data = {
                    {"Full Name", "Roll Number", "Email", "Department"}, // header
                    {"Dr. Unknown", "T999", "unknown@example.com", "Invalid Dept"} // data
            };
            MultipartFile file = createExcelFile(data);

            when(settingRepository.findByTypeAndValueIgnoreCaseAndStatusTrue("ROLE", "teacher"))
                    .thenReturn(Optional.of(roleTeacher));
            when(settingRepository.findByTypeAndValueIgnoreCaseAndStatusTrue("DEPARTMENT", "Invalid Dept"))
                    .thenReturn(Optional.empty());

            // when
            var result = service.importUsers("teachers", file);

            // then - row is rejected due to invalid department
            assertThat(result.success()).isEqualTo(0);
            assertThat(result.failed()).isEqualTo(1);
            assertThat(result.errors()).hasSize(1);
            assertThat(result.errors().get(0).row()).isEqualTo(2);
            assertThat(result.errors().get(0).field()).isEqualTo("Department");
            assertThat(result.errors().get(0).message()).contains("not found");
            verify(userRepository, never()).save(any(User.class));
        }

        // IMPUSER09: All blank row (skip)
        @Test
        @DisplayName("IMPUSER09 - should skip completely blank rows")
        void importUsers_blankRow_skipsRow() throws Exception {
            // given - Row 0: header, Row 1: blank, Row 2: valid data
            try (Workbook wb = new XSSFWorkbook()) {
                Sheet sheet = wb.createSheet("Users");
                // Row 0: header
                Row headerRow = sheet.createRow(0);
                headerRow.createCell(0, CellType.STRING).setCellValue("Full Name");
                headerRow.createCell(1, CellType.STRING).setCellValue("Roll Number");
                headerRow.createCell(2, CellType.STRING).setCellValue("Email");
                // Row 1: blank row
                // Row 2: valid data
                Row dataRow = sheet.createRow(2);
                dataRow.createCell(0, CellType.STRING).setCellValue("Alice");
                dataRow.createCell(1, CellType.STRING).setCellValue("SV001");
                dataRow.createCell(2, CellType.STRING).setCellValue("alice@example.com");

                ByteArrayOutputStream out = new ByteArrayOutputStream();
                wb.write(out);

                MultipartFile mockFile = mock(MultipartFile.class);
                byte[] bytes = out.toByteArray();
                when(mockFile.getInputStream()).thenAnswer(inv -> new ByteArrayInputStream(bytes));
                when(mockFile.isEmpty()).thenReturn(false);
                when(mockFile.getOriginalFilename()).thenReturn("import.xlsx");

                when(settingRepository.findByTypeAndValueIgnoreCaseAndStatusTrue("ROLE", "student"))
                        .thenReturn(Optional.of(roleStudent));
                when(userRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
                when(userRepository.existsByRollNumberIgnoreCase(anyString())).thenReturn(false);
                when(userRepository.save(any(User.class))).thenAnswer(inv -> {
                    User u = inv.getArgument(0);
                    u.setId(1L);
                    return u;
                });

                // when
                var result = service.importUsers("students", mockFile);

                // then - 1 valid row created (blank row skipped)
                assertThat(result.success()).isEqualTo(1);
                assertThat(result.errors()).isEmpty();
            }
        }

        // IMPUSER10: Import admins (no roll number needed)
        @Test
        @DisplayName("IMPUSER10 - should create admin without roll number")
        void importUsers_adminRole_createsWithoutRollNumber() throws Exception {
            // given - Row 0: header (2 columns), Row 1: data
            String[][] data = {
                    {"Full Name", "Email"}, // header
                    {"Admin User", "admin@example.com"}  // data
            };
            MultipartFile file = createExcelFile(data);

            when(settingRepository.findByTypeAndValueIgnoreCaseAndStatusTrue("ROLE", "admin"))
                    .thenReturn(Optional.of(roleAdmin));
            when(userRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
            when(userRepository.save(any(User.class))).thenAnswer(inv -> {
                User u = inv.getArgument(0);
                u.setId(1L);
                return u;
            });

            // when
            var result = service.importUsers("admins", file);

            // then - admin created without roll number
            assertThat(result.success()).isEqualTo(1);
            assertThat(result.errors()).isEmpty();
            ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
            verify(userRepository).save(captor.capture());
            assertThat(captor.getValue().getRollNumber()).isNull();
        }

        // IMPUSER11: Partial success (some valid, some invalid)
        @Test
        @DisplayName("IMPUSER11 - should create only valid rows when some rows have duplicate emails")
        void importUsers_partialSuccess_createsOnlyValidRows() throws Exception {
            // given - Row 0: header, Row 1: Alice (valid), Row 2: Bob (duplicate), Row 3: Charlie (valid)
            String[][] data = {
                    {"Full Name", "Roll Number", "Email"}, // header
                    {"Alice", "SV001", "alice@example.com"},    // valid
                    {"Bob", "SV002", "existing@example.com"},   // duplicate email
                    {"Charlie", "SV003", "charlie@example.com"} // valid
            };
            MultipartFile file = createExcelFile(data);

            when(settingRepository.findByTypeAndValueIgnoreCaseAndStatusTrue("ROLE", "student"))
                    .thenReturn(Optional.of(roleStudent));
            when(userRepository.existsByEmailIgnoreCase("alice@example.com")).thenReturn(false);
            when(userRepository.existsByEmailIgnoreCase("existing@example.com")).thenReturn(true); // duplicate
            when(userRepository.existsByEmailIgnoreCase("charlie@example.com")).thenReturn(false);
            when(userRepository.existsByRollNumberIgnoreCase(anyString())).thenReturn(false);
            when(userRepository.save(any(User.class))).thenAnswer(inv -> {
                User u = inv.getArgument(0);
                u.setId(1L);
                return u;
            });

            // when
            var result = service.importUsers("students", file);

            // then - 2 created (Alice and Charlie, Bob skipped)
            assertThat(result.success()).isEqualTo(2);
            assertThat(result.failed()).isEqualTo(1);
            assertThat(result.errors()).hasSize(1);
            assertThat(result.errors().get(0).row()).isEqualTo(3); // row 3 (1-indexed)
            assertThat(result.errors().get(0).message()).contains("already exists");
            verify(userRepository, times(2)).save(any(User.class));
        }

        // IMPUSER12: Teacher import with empty department cell (null department)
        @Test
        @DisplayName("IMPUSER12 - should create teacher with null department when department cell is empty")
        void importUsers_teacherEmptyDepartment_createsWithNullDept() throws Exception {
            // given - Row 0: header, Row 1: data with empty department
            String[][] data = {
                    {"Full Name", "Roll Number", "Email", "Department"}, // header
                    {"Dr. NoDept", "T001", "nodept@example.com", ""}  // data - empty department
            };
            MultipartFile file = createExcelFile(data);

            when(settingRepository.findByTypeAndValueIgnoreCaseAndStatusTrue("ROLE", "teacher"))
                    .thenReturn(Optional.of(roleTeacher));
            when(userRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
            when(userRepository.existsByRollNumberIgnoreCase(anyString())).thenReturn(false);
            when(userRepository.save(any(User.class))).thenAnswer(inv -> {
                User u = inv.getArgument(0);
                u.setId(1L);
                return u;
            });

            // when
            var result = service.importUsers("teachers", file);

            // then - teacher created with null department
            assertThat(result.success()).isEqualTo(1);
            assertThat(result.errors()).isEmpty();
            ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
            verify(userRepository).save(captor.capture());
            assertThat(captor.getValue().getDepartment()).isNull();
        }
    }
}
