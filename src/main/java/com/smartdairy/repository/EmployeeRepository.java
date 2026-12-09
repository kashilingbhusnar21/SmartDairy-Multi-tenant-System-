package com.smartdairy.repository;

import com.smartdairy.entity.Employee;
import com.smartdairy.entity.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    List<Employee> findByAdminOrderByFullNameAsc(User admin);

    List<Employee> findByAdminAndActiveOrderByFullNameAsc(User admin, Boolean active);

    Optional<Employee> findByIdAndAdmin(Long id, User admin);

    boolean existsByAdminAndPhone(User admin, String phone);

    @Query("""
            SELECT e FROM Employee e
            WHERE e.admin = :admin
              AND (:active IS NULL OR e.active = :active)
              AND (:q IS NULL OR :q = ''
                   OR LOWER(e.fullName) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(e.phone) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(e.role) LIKE LOWER(CONCAT('%', :q, '%')))
            ORDER BY e.fullName ASC
            """)
    List<Employee> searchByAdmin(
            @Param("admin") User admin,
            @Param("active") Boolean active,
            @Param("q") String query);
}
