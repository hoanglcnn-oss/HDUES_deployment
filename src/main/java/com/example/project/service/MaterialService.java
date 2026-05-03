package com.example.project.service;

import com.example.project.entity.ClassRoom;
import com.example.project.entity.Lesson;
import com.example.project.entity.Material;
import com.example.project.repository.ClassRoomRepository;
import com.example.project.repository.LessonRepository;
import com.example.project.repository.MaterialRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.*;
import java.util.List;
import java.util.UUID;

/**
 * [WHAT] Service quản lý việc tải lên và lưu trữ các Tài liệu (Material) học tập.
 * 
 * [WHY] Hỗ trợ hai loại tài liệu chính: tệp tin vật lý (PDF, Doc, Image) và liên kết video (YouTube). 
 * Service này chịu trách nhiệm xử lý tệp tin trên hệ thống lưu trữ (File System) và đồng bộ thông tin vào Database.
 * 
 * [ANNOTATIONS]
 * - @Service: Đăng ký bean nghiệp vụ.
 */
@Service
public class MaterialService {

    @Autowired private MaterialRepository materialRepository;
    @Autowired private LessonRepository lessonRepository;
    @Autowired private ClassRoomRepository classRoomRepository;

    @Value("${app.upload.dir:uploads}")
    private String uploadDir;

    /**
     * [WHAT] Lấy danh sách tài liệu chung của một bài học.
     * 
     * @param lessonId ID bài học.
     * @return Danh sách các thực thể Material.
     */
    public List<Material> getByLesson(Long lessonId) {
        return materialRepository.findByLesson_Id(lessonId);
    }

    /**
     * [WHAT] Lấy danh sách tài liệu được gán riêng cho bài học trong một lớp cụ thể.
     * 
     * @param lessonId ID bài học.
     * @param classId ID lớp học.
     * @return Danh sách các thực thể Material thuộc ngữ cảnh Lớp-Bài học.
     */
    public List<Material> getByLessonAndClass(Long lessonId, Long classId) {
        return materialRepository.findByLesson_IdAndClassRoom_Id(lessonId, classId);
    }

    /**
     * Validate that the given URL is a valid YouTube video link.
     * Throws IllegalArgumentException if not YouTube.
     */
    private static String validateYouTubeOrThrow(String rawUrl) {
        if (rawUrl == null) return null;
        String trimmed = rawUrl.trim();
        if (trimmed.isBlank()) return null;

        final URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Invalid URL format.");
        }

        String host = uri.getHost();
        if (host == null) {
            throw new IllegalArgumentException("Invalid URL format.");
        }
        host = host.toLowerCase();

        boolean isYouTube = host.equals("youtube.com")
                || host.endsWith(".youtube.com")
                || host.equals("youtu.be");
        if (!isYouTube) {
            throw new IllegalArgumentException("Only YouTube links are allowed (youtube.com or youtu.be).");
        }

        String path = uri.getPath() == null ? "" : uri.getPath();
        String query = uri.getQuery() == null ? "" : uri.getQuery();

        boolean hasId = false;
        if (host.equals("youtu.be")) {
            hasId = path.length() > 1;
        } else if (path.startsWith("/watch")) {
            hasId = query.contains("v=");
        } else if (path.startsWith("/embed/") || path.startsWith("/shorts/")) {
            hasId = path.split("/").length >= 3;
        }
        if (!hasId) {
            throw new IllegalArgumentException("YouTube link must point to a video (watch?v=..., youtu.be/..., /embed/... or /shorts/...).");
        }

        return trimmed;
    }

    /**
     * [WHAT] Thực hiện tải lên và lưu trữ tệp tin vật lý.
     * 
     * [WHY] Tệp tin được gán mã UUID để tránh trùng lặp tên file trên server và đảm bảo tính duy nhất của URL.
     * 
     * @param lessonId ID bài học.
     * @param classId ID lớp học.
     * @param file Đối tượng MultipartFile từ yêu cầu tải lên.
     * @return Thực thể Material đã được lưu.
     * @throws IOException Nếu gặp lỗi trong quá trình ghi tệp lên đĩa.
     */
    public Material uploadFile(Long lessonId, Long classId, MultipartFile file) throws IOException {
        // [STEP 1] Xác thực sự tồn tại của bài học và lớp
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new RuntimeException("Lesson not found"));
        ClassRoom classRoom = classRoomRepository.findById(classId)
                .orElseThrow(() -> new RuntimeException("Class not found"));

        // [STEP 2] Xử lý thư mục lưu trữ vật lý
        Path uploadPath = Paths.get(uploadDir);
        if (!Files.exists(uploadPath)) Files.createDirectories(uploadPath);

        // [STEP 3] Tạo tên file duy nhất (UUID) và lưu file
        String originalName = file.getOriginalFilename();
        String savedName = UUID.randomUUID() + "_" + originalName;
        Path filePath = uploadPath.resolve(savedName);
        Files.copy(file.getInputStream(), filePath, StandardCopyOption.REPLACE_EXISTING);

        // [STEP 4] Tạo bản ghi metadata trong cơ sở dữ liệu
        Material material = new Material();
        material.setLesson(lesson);
        material.setClassRoom(classRoom);
        material.setFileName(originalName);
        material.setFileUrl("/uploads/" + savedName);
        material.setType("file");
        return materialRepository.save(material);
    }

    /**
     * [WHAT] Gán một liên kết video YouTube làm tài liệu bài học.
     * 
     * @param lessonId ID bài học.
     * @param classId ID lớp học.
     * @param youtubeUrl Đường dẫn video YouTube.
     * @return Thực thể Material loại 'youtube'.
     */
    public Material addYoutubeLink(Long lessonId, Long classId, String youtubeUrl) {
        String validated = validateYouTubeOrThrow(youtubeUrl);
        if (validated == null) {
            throw new IllegalArgumentException("Please enter a valid YouTube link.");
        }
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new RuntimeException("Lesson not found"));
        ClassRoom classRoom = classRoomRepository.findById(classId)
                .orElseThrow(() -> new RuntimeException("Class not found"));

        Material material = new Material();
        material.setLesson(lesson);
        material.setClassRoom(classRoom);
        material.setVideoUrl(validated);
        material.setFileName("YouTube Video");
        material.setType("youtube");
        return materialRepository.save(material);
    }

    /**
     * [WHAT] Xóa tài liệu bài học khỏi hệ thống.
     * 
     * @param materialId ID tài liệu cần xóa.
     */
    public void delete(Long materialId) {
        materialRepository.deleteById(materialId);
    }
}