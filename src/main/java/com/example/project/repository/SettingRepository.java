package com.example.project.repository;

import com.example.project.entity.Setting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SettingRepository extends JpaRepository<Setting, Long>, JpaSpecificationExecutor<Setting> {
    List<Setting> findByTypeAndStatusTrue(String type);
    List<Setting> findByTypeAndStatus(String type, Boolean status);
    Optional<Setting> findFirstByTypeAndStatusTrueOrderByDisplayOrderDescSettingIdDesc(String type);
    Optional<Setting> findByTypeAndValueIgnoreCaseAndStatusTrue(String type, String value);
    boolean existsByTypeAndValueIgnoreCase(String type, String value);
    boolean existsByTypeAndValueIgnoreCaseAndIdNot(String type, String value, Long id);
}
