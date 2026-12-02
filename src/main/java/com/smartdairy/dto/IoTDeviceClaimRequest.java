package com.smartdairy.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class IoTDeviceClaimRequest {

    @NotBlank(message = "Hardware device key is required")
    @Size(max = 64, message = "Device key must not exceed 64 characters")
    private String deviceKey;

    @Size(max = 100, message = "Device name must not exceed 100 characters")
    private String deviceName;
}
