package com.smartdairy.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Data;

@Data
public class EmployeeRequest {

    @NotBlank(message = "Full name is required")
    @Size(max = 100, message = "Full name must not exceed 100 characters")
    private String fullName;

    @NotBlank(message = "Phone number is required")
    @Pattern(regexp = "^[0-9+\\-\\s]{7,15}$", message = "Enter a valid phone number (7-15 digits)")
    private String phone;

    @NotBlank(message = "Role / designation is required")
    @Size(max = 50, message = "Role must not exceed 50 characters")
    private String role;

    @Size(max = 20, message = "Shift must not exceed 20 characters")
    private String shift = "FULL_DAY";

    private LocalDate joiningDate;

    @NotNull(message = "Monthly salary is required")
    @DecimalMin(value = "0.00", message = "Monthly salary cannot be negative")
    private BigDecimal monthlySalary;

    @DecimalMin(value = "0.00", message = "Paid amount cannot be negative")
    private BigDecimal paidAmount;
}
