package com.example.project.util;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

/**
 * [WHAT] Tiện ích xử lý tệp tin Excel (tạo template, cấu hình style).
 * [WHY] Hỗ trợ tính năng nhập liệu hàng loạt (Bulk Import) cho các đối tượng như Sinh viên, Giáo viên.
 * Việc cung cấp các template có sẵn giúp giảm thiểu lỗi nhập liệu từ phía người dùng.
 */
public class ExcelUtils {

    private ExcelUtils() {}

    /**
     * [WHAT] Tạo một template Excel đơn giản với tiêu đề và dữ liệu mẫu.
     * [WHY] Cung cấp khung sườn dữ liệu để người dùng biết chính xác các cột cần điền.
     *
     * @param headers    Mảng các chuỗi tiêu đề cột cho hàng đầu tiên.
     * @param sampleRows Danh sách các mảng chuỗi chứa dữ liệu ví dụ.
     * @return Mảng byte chứa nội dung tệp .xlsx.
     * @throws IOException nếu có lỗi trong quá trình ghi tệp.
     */
    public static byte[] createTemplate(String[] headers, List<String[]> sampleRows) throws IOException {
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Template");

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            if (sampleRows != null) {
                int rowNum = 1;
                for (String[] rowData : sampleRows) {
                    Row row = sheet.createRow(rowNum++);
                    for (int i = 0; i < rowData.length; i++) {
                        row.createCell(i).setCellValue(rowData[i]);
                    }
                }
            }

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(bos);
            return bos.toByteArray();
        }
    }

    /**
     * [WHAT] Tạo template Excel chuyên dụng cho việc nhập người dùng theo vai trò.
     * [WHY] Tự động hóa việc tạo mẫu nhập liệu cho từng loại người dùng (Teacher, Student, Admin)
     * với các yêu cầu trường dữ liệu khác nhau và hướng dẫn đi kèm.
     *
     * @param roleKey     Loại vai trò (ví dụ: "teachers", "students").
     * @param departments Danh sách các phòng ban hiện có (để gợi ý cho giáo viên).
     * @return Mảng byte chứa nội dung tệp .xlsx đã được định dạng.
     * @throws IOException nếu có lỗi trong quá trình ghi tệp.
     */
    public static byte[] generateUserTemplate(String roleKey, List<String> departments) throws IOException {
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Users");

            CellStyle headerStyle = createHeaderStyle(workbook);
            CellStyle noteStyle = createNoteStyle(workbook);

            int rowNum = 0;
            String[] headers;
            String[][] sampleData;

            switch (roleKey) {
                case "teachers" -> {
                    headers = new String[]{"Full Name", "Roll Number", "Email", "Department"};
                    sampleData = new String[][]{
                            {"Nguyen Van A", "TC001", "nguyenvana@example.edu", departments.isEmpty() ? "Computer Science" : departments.get(0)},
                            {"Tran Thi B", "TC002", "tranthib@example.edu", departments.size() > 1 ? departments.get(1) : "Mathematics"}
                    };
                }
                case "students" -> {
                    headers = new String[]{"Full Name", "Roll Number", "Email"};
                    sampleData = new String[][]{
                            {"Le Van C", "STU001", "levanc@example.edu"},
                            {"Pham Thi D", "STU002", "phamthid@example.edu"}
                    };
                }
                case "admins" -> {
                    headers = new String[]{"Full Name", "Email"};
                    sampleData = new String[][]{
                            {"Admin User", "admin1@example.edu"},
                            {"System Admin", "sysadmin@example.edu"}
                    };
                }
                case "training-departments" -> {
                    headers = new String[]{"Full Name", "Email"};
                    sampleData = new String[][]{
                            {"Training Staff 1", "training1@example.edu"},
                            {"Training Staff 2", "training2@example.edu"}
                    };
                }
                default -> throw new IllegalArgumentException("Invalid role: " + roleKey);
            }

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }
            rowNum = 1;

            for (String[] rowData : sampleData) {
                Row row = sheet.createRow(rowNum++);
                for (int i = 0; i < rowData.length; i++) {
                    row.createCell(i).setCellValue(rowData[i]);
                }
            }

            rowNum++;
            Row noteRow = sheet.createRow(rowNum);
            Cell noteCell = noteRow.createCell(0);
            noteCell.setCellValue(getUserTemplateNote(roleKey, departments));
            noteCell.setCellStyle(noteStyle);

            for (int i = 0; i < headers.length; i++) {
                sheet.setColumnWidth(i, 5000 * 2);
            }

            workbook.write(out);
            return out.toByteArray();
        }
    }

    /**
     * [WHAT] Tạo style cho hàng tiêu đề (Header).
     * [WHY] Làm nổi bật tiêu đề với màu nền xanh và chữ trắng để người dùng dễ phân biệt.
     */
    private static CellStyle createHeaderStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        style.setAlignment(HorizontalAlignment.CENTER);
        return style;
    }

    /**
     * [WHAT] Tạo style cho phần ghi chú hướng dẫn (Notes).
     * [WHY] Sử dụng chữ in nghiêng và màu xám để tránh nhầm lẫn với dữ liệu thật.
     */
    private static CellStyle createNoteStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setItalic(true);
        font.setColor(IndexedColors.GREY_50_PERCENT.getIndex());
        font.setFontHeightInPoints((short) 10);
        style.setFont(font);
        style.setWrapText(true);
        return style;
    }

    /**
     * [WHAT] Xây dựng nội dung ghi chú hướng dẫn cho từng loại template.
     * [WHY] Cung cấp các ràng buộc cụ thể (ví dụ: Roll Number là bắt buộc) trực tiếp trong file Excel.
     */
    private static String getUserTemplateNote(String roleKey, List<String> departments) {
        StringBuilder sb = new StringBuilder();
        sb.append("NOTES:\n");
        sb.append("- Do not modify the header row\n");
        sb.append("- Do not include this notes section in your import file\n");

        switch (roleKey) {
            case "teachers" -> {
                sb.append("- Roll Number is required (e.g., TC001)\n");
                sb.append("- Department must match exactly (available: ");
                sb.append(String.join(", ", departments.isEmpty() ? List.of("Computer Science", "Mathematics") : departments));
                sb.append(")\n");
                sb.append("- Email must be unique");
            }
            case "students" -> {
                sb.append("- Roll Number is required (e.g., STU001)\n");
                sb.append("- Email must be unique");
            }
            case "admins", "training-departments" -> {
                sb.append("- No Roll Number required\n");
                sb.append("- Email must be unique");
            }
        }

        return sb.toString();
    }
}
