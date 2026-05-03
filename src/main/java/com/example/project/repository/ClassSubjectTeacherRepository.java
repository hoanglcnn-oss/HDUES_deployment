package com.example.project.repository;

import com.example.project.entity.ClassSubjectTeacher;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ClassSubjectTeacherRepository extends JpaRepository<ClassSubjectTeacher, Long> {
    List<ClassSubjectTeacher> findByClassRoom_Id(Long classId);
    Optional<ClassSubjectTeacher> findByClassRoom_IdAndSubject_Id(Long classId, Long subjectId);

    List<ClassSubjectTeacher> findByTeacher_Id(Long teacherId);
    List<ClassSubjectTeacher> findByTeacher_IdAndClassRoom_Semester_Id(Long teacherId, Long semesterId);

    @Query("SELECT cst FROM ClassSubjectTeacher cst " +
           "JOIN FETCH cst.classRoom cr " +
           "JOIN FETCH cr.semester " +
           "JOIN FETCH cst.subject " +
           "WHERE cst.teacher.id = :teacherId")
    List<ClassSubjectTeacher> findByTeacherIdWithDetails(@Param("teacherId") Long teacherId);

    boolean existsByClassRoom_IdAndTeacher_Id(Long classId, Long teacherId);
    boolean existsByClassRoom_IdAndSubject_IdAndTeacher_Id(Long classId, Long subjectId, Long teacherId);
}
