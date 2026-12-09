package com.smartdairy.service.impl;

import com.smartdairy.dto.EmployeeRequest;
import com.smartdairy.dto.EmployeeResponse;
import com.smartdairy.entity.Employee;
import com.smartdairy.entity.User;
import com.smartdairy.exception.ResourceNotFoundException;
import com.smartdairy.repository.EmployeeRepository;
import com.smartdairy.service.EmployeeService;
import com.smartdairy.service.UserService;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EmployeeServiceImpl implements EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final UserService userService;

    @Override
    @Transactional
    public EmployeeResponse createEmployee(EmployeeRequest request) {
        User admin = userService.getLoggedInUser();
        String normalizedPhone = request.getPhone().trim();

        if (employeeRepository.existsByAdminAndPhone(admin, normalizedPhone)) {
            throw new IllegalArgumentException("An employee with this phone number already exists");
        }

        Employee employee = new Employee();
        employee.setAdmin(admin);
        employee.setActive(true);
        applyRequest(employee, request, normalizedPhone);

        return mapToResponse(employeeRepository.save(employee));
    }

    @Override
    @Transactional
    public EmployeeResponse updateEmployee(Long id, EmployeeRequest request) {
        User admin = userService.getLoggedInUser();
        Employee existing = findOwnedEmployee(id, admin);
        String normalizedPhone = request.getPhone().trim();

        if (!existing.getPhone().equals(normalizedPhone)
                && employeeRepository.existsByAdminAndPhone(admin, normalizedPhone)) {
            throw new IllegalArgumentException("An employee with this phone number already exists");
        }

        applyRequest(existing, request, normalizedPhone);
        return mapToResponse(employeeRepository.save(existing));
    }

    @Override
    @Transactional
    public void deleteEmployee(Long id) {
        User admin = userService.getLoggedInUser();
        Employee existing = findOwnedEmployee(id, admin);
        employeeRepository.delete(existing);
    }

    @Override
    @Transactional
    public EmployeeResponse activateEmployee(Long id) {
        User admin = userService.getLoggedInUser();
        Employee existing = findOwnedEmployee(id, admin);
        existing.setActive(true);
        return mapToResponse(employeeRepository.save(existing));
    }

    @Override
    @Transactional
    public EmployeeResponse deactivateEmployee(Long id) {
        User admin = userService.getLoggedInUser();
        Employee existing = findOwnedEmployee(id, admin);
        existing.setActive(false);
        return mapToResponse(employeeRepository.save(existing));
    }

    @Override
    @Transactional
    public EmployeeResponse recordSalaryPayment(Long id, BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Payment amount must be greater than zero");
        }
        User admin = userService.getLoggedInUser();
        Employee existing = findOwnedEmployee(id, admin);
        BigDecimal currentPaid = existing.getPaidAmount() != null ? existing.getPaidAmount() : BigDecimal.ZERO;
        existing.setPaidAmount(currentPaid.add(amount));
        return mapToResponse(employeeRepository.save(existing));
    }

    @Override
    @Transactional
    public List<EmployeeResponse> resetMonthlyPayments(boolean carryForwardAdvance) {
        User admin = userService.getLoggedInUser();
        List<Employee> employees = employeeRepository.findByAdminAndActiveOrderByFullNameAsc(admin, true);
        for (Employee emp : employees) {
            if (carryForwardAdvance) {
                BigDecimal salary = emp.getMonthlySalary() != null ? emp.getMonthlySalary() : BigDecimal.ZERO;
                BigDecimal paid = emp.getPaidAmount() != null ? emp.getPaidAmount() : BigDecimal.ZERO;
                BigDecimal advance = paid.subtract(salary);
                emp.setPaidAmount(advance.compareTo(BigDecimal.ZERO) > 0 ? advance : BigDecimal.ZERO);
            } else {
                emp.setPaidAmount(BigDecimal.ZERO);
            }
        }
        return employeeRepository.saveAll(employees).stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmployeeResponse> getEmployees(Boolean active, String query) {
        User admin = userService.getLoggedInUser();
        String trimmedQuery = (query == null || query.isBlank()) ? null : query.trim();
        return employeeRepository.searchByAdmin(admin, active, trimmedQuery).stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public EmployeeResponse getEmployeeById(Long id) {
        User admin = userService.getLoggedInUser();
        return mapToResponse(findOwnedEmployee(id, admin));
    }

    private Employee findOwnedEmployee(Long id, User admin) {
        return employeeRepository.findByIdAndAdmin(id, admin)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found with id: " + id));
    }

    private void applyRequest(Employee employee, EmployeeRequest request, String normalizedPhone) {
        employee.setFullName(request.getFullName().trim());
        employee.setPhone(normalizedPhone);
        employee.setRole(request.getRole().trim());
        employee.setShift(
                request.getShift() == null || request.getShift().isBlank()
                        ? "FULL_DAY"
                        : request.getShift().trim().toUpperCase());
        employee.setJoiningDate(request.getJoiningDate());
        employee.setMonthlySalary(
                request.getMonthlySalary() != null ? request.getMonthlySalary() : BigDecimal.ZERO);
        if (request.getPaidAmount() != null) {
            employee.setPaidAmount(request.getPaidAmount());
        } else if (employee.getPaidAmount() == null) {
            employee.setPaidAmount(BigDecimal.ZERO);
        }
    }

    private EmployeeResponse mapToResponse(Employee employee) {
        BigDecimal salary = employee.getMonthlySalary() != null ? employee.getMonthlySalary() : BigDecimal.ZERO;
        BigDecimal paid = employee.getPaidAmount() != null ? employee.getPaidAmount() : BigDecimal.ZERO;
        BigDecimal pending = salary.subtract(paid);

        return EmployeeResponse.builder()
                .id(employee.getId())
                .fullName(employee.getFullName())
                .phone(employee.getPhone())
                .role(employee.getRole())
                .shift(employee.getShift())
                .joiningDate(employee.getJoiningDate())
                .monthlySalary(salary)
                .paidAmount(paid)
                .pendingBalance(pending)
                .active(employee.getActive())
                .createdAt(employee.getCreatedAt())
                .updatedAt(employee.getUpdatedAt())
                .build();
    }
}
