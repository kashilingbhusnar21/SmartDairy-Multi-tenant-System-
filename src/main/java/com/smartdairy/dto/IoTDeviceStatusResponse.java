package com.smartdairy.dto;

import com.smartdairy.entity.IoTDevice.DeviceStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IoTDeviceStatusResponse {
    private String deviceKey;
    private DeviceStatus status;
    private boolean claimed;
    private boolean active;
    private String dairyEmail;
    private String message;
}
