package com.example.project.repository;

import com.example.project.entity.Subject;
import com.example.project.entity.Setting;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SubjectRepository extends JpaRepository<Subject, Long> {
    List<Subject> findByStatusTrueOrderByCodeAsc();

    Page<Subject> findByCodeContainingIgnoreCaseOrNameContainingIgnoreCase(String code, String name, Pageable pageable);

    Page<Subject> findByNameContainingIgnoreCase(String name, Pageable pageable);

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndIdNot(String code, Long id);

    List<Subject> findByMajorAndSemesterIndexOrderByDisplayOrderAsc(Setting major, Integer semesterIndex);

    List<Subject> findBySemesterIndexOrderByDisplayOrderAsc(Integer semesterIndex);

    List<Subject> findByMajorIsNullAndSemesterIndexOrderByDisplayOrderAsc(Integer semesterIndex);

    List<Subject> findByMajorOrderBySemesterIndexAsc(Setting major);

    List<Subject> findBySemesterIndexIsNull();

    @Modifying
    @Query("UPDATE Subject s SET s.displayOrder = s.displayOrder - 1 WHERE s.semesterIndex = :semesterIndex AND s.displayOrder > :fromOrder AND s.displayOrder <= :toOrder")
    int shiftPositionsForward(@Param("semesterIndex") Integer semesterIndex, @Param("fromOrder") Integer fromOrder, @Param("toOrder") Integer toOrder);

    @Modifying
    @Query("UPDATE Subject s SET s.displayOrder = s.displayOrder + 1 WHERE s.semesterIndex = :semesterIndex AND s.displayOrder >= :fromOrder AND s.displayOrder < :toOrder")
    int shiftPositionsBackward(@Param("semesterIndex") Integer semesterIndex, @Param("fromOrder") Integer fromOrder, @Param("toOrder") Integer toOrder);

    @Modifying
    @Query("UPDATE Subject s SET s.displayOrder = s.displayOrder - 1 WHERE s.semesterIndex = :semesterIndex AND s.displayOrder > :position")
    int decrementSourcePositions(@Param("semesterIndex") Integer semesterIndex, @Param("position") Integer position);

    @Modifying
    @Query("UPDATE Subject s SET s.displayOrder = s.displayOrder + 1 WHERE s.semesterIndex = :semesterIndex AND s.displayOrder >= :position")
    int incrementTargetPositions(@Param("semesterIndex") Integer semesterIndex, @Param("position") Integer position);

    @Query("SELECT COALESCE(MAX(s.displayOrder), 0) FROM Subject s WHERE s.semesterIndex = :semesterIndex")
    Integer findMaxDisplayOrder(@Param("semesterIndex") Integer semesterIndex);

    @Query("SELECT COALESCE(MAX(s.displayOrder), 0) FROM Subject s WHERE s.major = :major AND s.semesterIndex = :semesterIndex")
    Integer findMaxDisplayOrderByMajor(@Param("major") Setting major, @Param("semesterIndex") Integer semesterIndex);
}
