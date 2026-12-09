package com.smartdairy.service;

import com.smartdairy.dto.EmployeeRequest;
import com.smartdairy.dto.EmployeeResponse;
import java.math.BigDecimal;
import java.util.List;

public interface EmployeeService {

    EmployeeResponse createEmployee(EmployeeRequest request);

    EmployeeResponse updateEmployee(Long id, EmployeeRequest request);

    void deleteEmployee(Long id);

    EmployeeResponse activateEmployee(Long id);

    EmployeeResponse deactivateEmployee(Long id);

    EmployeeResponse recordSalaryPayment(Long id, BigDecimal amount);

    List<EmployeeResponse> resetMonthlyPayments(boolean carryForwardAdvance);

    List<EmployeeResponse> getEmployees(Boolean active, String query);

    EmployeeResponse getEmployeeById(Long id);
}
