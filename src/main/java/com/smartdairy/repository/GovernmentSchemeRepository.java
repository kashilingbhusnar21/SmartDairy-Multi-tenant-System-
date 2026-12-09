package com.smartdairy.repository;

import com.smartdairy.entity.GovernmentScheme;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GovernmentSchemeRepository extends JpaRepository<GovernmentScheme, Long> {

    List<GovernmentScheme> findByActiveTrueOrderByIdAsc();

    List<GovernmentScheme> findByActiveTrueAndCategoryInOrderByIdAsc(List<String> categories);

    java.util.Optional<GovernmentScheme> findByCode(String code);

    boolean existsByCode(String code);
}
