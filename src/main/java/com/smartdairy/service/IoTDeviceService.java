package com.smartdairy.service;

import com.smartdairy.dto.IoTDeviceClaimRequest;
import com.smartdairy.dto.IoTDeviceResponse;
import com.smartdairy.dto.IoTDeviceStatusResponse;
import com.smartdairy.entity.IoTDevice;
import com.smartdairy.entity.IoTDevice.DeviceStatus;
import com.smartdairy.entity.User;
import com.smartdairy.exception.ResourceNotFoundException;
import com.smartdairy.repository.IoTDeviceRepository;
import com.smartdairy.repository.UserRepository;
import com.smartdairy.security.SecurityUtil;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages factory-provisioned IoT hardware keys, multi-tenant device claiming,
 * and M2M device status verification.
 */
@Service
@RequiredArgsConstructor
public class IoTDeviceService {

    private final IoTDeviceRepository iotDeviceRepository;
    private final UserRepository userRepository;

    @Transactional
    public IoTDeviceResponse claimDevice(IoTDeviceClaimRequest request) {
        User admin = getCurrentAdmin();
        String normalizedKey = request.getDeviceKey().trim().toUpperCase();

        IoTDevice device = iotDeviceRepository.findByDeviceKeyIgnoreCase(normalizedKey)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Invalid Hardware Key '" + normalizedKey + "'. Please check the key on your IoT box."));

        if (device.getStatus() == DeviceStatus.DISABLED) {
            throw new IllegalStateException("Hardware device '" + normalizedKey + "' is disabled.");
        }

        if (device.getStatus() == DeviceStatus.CLAIMED && device.getAdmin() != null) {
            if (!device.getAdmin().getId().equals(admin.getId())) {
                throw new IllegalStateException(
                        "Hardware Key '" + normalizedKey + "' is already claimed by another dairy.");
            }
            if (request.getDeviceName() != null && !request.getDeviceName().isBlank()) {
                device.setDeviceName(request.getDeviceName().trim());
                device = iotDeviceRepository.save(device);
            }
            return toResponse(device);
        }

        device.setAdmin(admin);
        device.setStatus(DeviceStatus.CLAIMED);
        device.setClaimedAt(Instant.now());
        if (request.getDeviceName() != null && !request.getDeviceName().isBlank()) {
            device.setDeviceName(request.getDeviceName().trim());
        }

        return toResponse(iotDeviceRepository.save(device));
    }

    @Transactional(readOnly = true)
    public List<IoTDeviceResponse> listMyDevices() {
        User admin = getCurrentAdmin();
        return iotDeviceRepository.findByAdminOrderByClaimedAtDesc(admin)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public void unpairDevice(Long deviceId) {
        User admin = getCurrentAdmin();
        IoTDevice device = iotDeviceRepository.findByIdAndAdmin(deviceId, admin)
                .orElseThrow(() -> new ResourceNotFoundException("IoT device not found for this dairy."));

        device.setAdmin(null);
        device.setStatus(DeviceStatus.UNCLAIMED);
        device.setClaimedAt(null);
        iotDeviceRepository.save(device);
    }

    @Transactional(readOnly = true)
    public IoTDeviceStatusResponse getDeviceStatus(String deviceKey) {
        if (deviceKey == null || deviceKey.isBlank()) {
            throw new IllegalArgumentException("Header 'X-Device-Key' is required.");
        }
        String normalizedKey = deviceKey.trim().toUpperCase();
        Optional<IoTDevice> deviceOpt = iotDeviceRepository.findByDeviceKeyIgnoreCase(normalizedKey);
        if (deviceOpt.isEmpty()) {
            return IoTDeviceStatusResponse.builder()
                    .deviceKey(normalizedKey)
                    .status(null)
                    .claimed(false)
                    .active(false)
                    .message("Unknown hardware key.")
                    .build();
        }

        IoTDevice device = deviceOpt.get();
        boolean claimed = device.getStatus() == DeviceStatus.CLAIMED && device.getAdmin() != null;
        return IoTDeviceStatusResponse.builder()
                .deviceKey(device.getDeviceKey())
                .status(device.getStatus())
                .claimed(claimed)
                .active(claimed)
                .dairyEmail(claimed ? device.getAdmin().getEmail() : null)
                .message(claimed ? "Paired and ready." : "Waiting to be claimed in Dairy360 app.")
                .build();
    }

    /**
     * Resolves an authenticated tenant from a registered hardware key in iot_devices.
     * Returns empty if the key is not a factory-registered hardware key (allowing optional simulator fallback).
     */
    @Transactional
    public Optional<User> resolveRegisteredDeviceAdmin(String deviceKey) {
        Optional<IoTDevice> deviceOpt = iotDeviceRepository.findByDeviceKeyIgnoreCase(deviceKey.trim());
        if (deviceOpt.isEmpty()) {
            return Optional.empty();
        }

        IoTDevice device = deviceOpt.get();
        if (device.getStatus() == DeviceStatus.DISABLED) {
            throw new IllegalStateException("Hardware device [" + device.getDeviceKey() + "] is disabled.");
        }
        if (device.getStatus() != DeviceStatus.CLAIMED || device.getAdmin() == null) {
            throw new IllegalStateException(
                    "Hardware device [" + device.getDeviceKey() + "] is not paired yet. Claim it in Dairy360 first.");
        }

        device.setLastSeenAt(Instant.now());
        iotDeviceRepository.save(device);
        return Optional.of(device.getAdmin());
    }

    private User getCurrentAdmin() {
        String email = SecurityUtil.getCurrentUsername();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated dairy user not found: " + email));
    }

    private IoTDeviceResponse toResponse(IoTDevice device) {
        return IoTDeviceResponse.builder()
                .id(device.getId())
                .deviceKey(device.getDeviceKey())
                .deviceName(device.getDeviceName())
                .status(device.getStatus())
                .dairyEmail(device.getAdmin() != null ? device.getAdmin().getEmail() : null)
                .claimedAt(device.getClaimedAt())
                .lastSeenAt(device.getLastSeenAt())
                .build();
    }
}
