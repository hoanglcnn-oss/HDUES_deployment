package com.example.project.repository;

import com.example.project.entity.ClassRoom;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ClassRoomRepository extends JpaRepository<ClassRoom, Long> {

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndIdNot(String code, Long id);

    long countBySubjects_Id(Long subjectId);

    @Query("SELECT DISTINCT c.code FROM ClassRoom c JOIN c.subjects s WHERE s.id = :subjectId ORDER BY c.code")
    List<String> findClassCodesBySubjectId(@Param("subjectId") Long subjectId);

    @Query("SELECT DISTINCT c FROM ClassRoom c " +
       "LEFT JOIN c.subjects s " +
       "LEFT JOIN c.semester sem " +
       "WHERE (:semesterId IS NULL OR sem.settingId = :semesterId) " +
       "AND (:subjectId IS NULL OR s.id = :subjectId) " +
       "AND (:status IS NULL OR c.status = :status) " +
       "AND (CAST(:search AS String) IS NULL OR LOWER(c.code) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))")
    Page<ClassRoom> findAllWithFilters(
        @Param("semesterId") Long semesterId,
        @Param("subjectId") Long subjectId,
        @Param("status") Boolean status,
        @Param("search") String search,
        Pageable pageable);

    @Query("SELECT c FROM ClassRoom c JOIN c.students s WHERE s.id = :studentId AND c.status = true")
    List<ClassRoom> findByStudentId(@Param("studentId") Long studentId);

    @Query("SELECT DISTINCT c FROM ClassRoom c " +
       "LEFT JOIN FETCH c.teacher t " +
       "LEFT JOIN FETCH c.subjects sb " +
       "LEFT JOIN FETCH c.semester sem " +
       "JOIN c.students s " +
       "WHERE s.id = :studentId AND sem.settingId = :semesterId AND c.status = true")
    List<ClassRoom> findByStudentIdAndSemesterId(@Param("studentId") Long studentId, @Param("semesterId") Long semesterId);

    @Query("SELECT DISTINCT c FROM ClassRoom c " +
       "LEFT JOIN FETCH c.teacher t " +
       "LEFT JOIN FETCH c.subjects s " +
       "LEFT JOIN FETCH c.semester sem " +
       "WHERE t.id = :teacherId AND c.status = true")
    List<ClassRoom> findByTeacher_Id(@Param("teacherId") Long teacherId);

    @Query("SELECT DISTINCT c FROM ClassRoom c " +
       "LEFT JOIN FETCH c.teacher t " +
       "LEFT JOIN FETCH c.subjects s " +
       "LEFT JOIN FETCH c.semester sem " +
       "WHERE t.id = :teacherId AND sem.settingId = :semesterId AND c.status = true")
    List<ClassRoom> findByTeacherIdAndSemesterId(@Param("teacherId") Long teacherId, @Param("semesterId") Long semesterId);

    boolean existsByIdAndStudents_Id(Long id, Long studentId);

    boolean existsByIdAndTeacher_Id(Long id, Long teacherId);

    long countByStatusTrue();

    List<ClassRoom> findByStatusTrue(PageRequest pageRequest);

    @Query("SELECT st.value, COUNT(DISTINCT c.id) FROM ClassRoom c JOIN c.subjects sb JOIN sb.major st WHERE c.status = true AND st IS NOT NULL GROUP BY st.value ORDER BY st.value")
    List<Object[]> countClassesPerMajorLikeChart();
}
