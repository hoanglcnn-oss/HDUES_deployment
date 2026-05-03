package com.example.project.repository;

import com.example.project.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByRollNumber(String rollNumber);
    Optional<User> findByEmail(String email);
    Optional<User> findByEmailIgnoreCase(String email);
    Optional<User> findByUsername(String username);
    boolean existsByUsernameIgnoreCase(String username);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByRollNumberIgnoreCase(String rollNumber);

    List<User> findByRole_ValueAndStatus(String roleValue, Boolean status);

    @Query("""
            SELECT u FROM User u
            WHERE u.role.settingId = :roleId
              AND (
                :search IS NULL
                OR :search = ''
                OR LOWER(COALESCE(u.fullName, '')) LIKE LOWER(CONCAT('%', :search, '%'))
                OR LOWER(COALESCE(u.rollNumber, '')) LIKE LOWER(CONCAT('%', :search, '%'))
                OR LOWER(COALESCE(u.email, '')) LIKE LOWER(CONCAT('%', :search, '%'))
              )
            ORDER BY u.id DESC
            """)
    Page<User> searchByRole(@Param("roleId") Long roleId, @Param("search") String search, Pageable pageable);

    @Query("SELECT COUNT(u) FROM User u WHERE LOWER(u.role.value) = 'student' AND u.status = true")
    long countActiveStudents();

    @Query("SELECT u.department.value, COUNT(u) FROM User u WHERE u.department IS NOT NULL GROUP BY u.department.value")
    List<Object[]> countByDepartment();
}