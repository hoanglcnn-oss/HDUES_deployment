package com.example.project.specification;

import com.example.project.entity.Lesson;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

/**
 * [WHAT] Cấu hình các điều kiện truy vấn động cho thực thể Lesson (Bài học).
 * [WHY] Sử dụng JPA Specification giúp xây dựng các câu truy vấn phức tạp một cách linh hoạt, 
 * kết hợp nhiều tiêu chí lọc (mã lớp, trạng thái, tìm kiếm) mà không cần định nghĩa 
 * quá nhiều phương thức tĩnh trong Repository.
 */
public class LessonSpecification {

    /**
     * [WHAT] Tạo đối tượng Specification để lọc danh sách bài học.
     * [WHY] Phương thức này đóng gói logic lọc theo classId, status và search string. 
     * Ngoài ra, nó cưỡng chế việc sắp xếp theo 'lessonOrder' ASC để đảm bảo các bài học 
     * luôn hiển thị đúng thứ tự trong chương trình học.
     *
     * @param classId ID của lớp học cần lọc
     * @param status Trạng thái bài học (Active/Inactive)
     * @param search Từ khóa tìm kiếm theo tiêu đề bài học
     * @return Specification chứa các điều kiện lọc và sắp xếp
     */
    public static Specification<Lesson> withFilters(Long classId, Boolean status, String search) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (classId != null) {
                predicates.add(criteriaBuilder.equal(root.get("classObj").get("id"), classId));
            }

            if (status != null) {
                predicates.add(criteriaBuilder.equal(root.get("status"), status));
            }

            if (search != null && !search.isBlank()) {
                predicates.add(criteriaBuilder.like(
                        criteriaBuilder.lower(root.get("title")),
                        "%" + search.toLowerCase() + "%"
                ));
            }

            // [WHY] Luôn đảm bảo bài học được trả về theo thứ tự bài giảng (lessonOrder).
            query.orderBy(criteriaBuilder.asc(root.get("lessonOrder")));

            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }
}
