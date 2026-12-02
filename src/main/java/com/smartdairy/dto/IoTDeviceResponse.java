package com.smartdairy.dto;

import com.smartdairy.entity.IoTDevice.DeviceStatus;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IoTDeviceResponse {
    private Long id;
    private String deviceKey;
    private String deviceName;
    private DeviceStatus status;
    private String dairyEmail;
    private Instant claimedAt;
    private Instant lastSeenAt;
}
