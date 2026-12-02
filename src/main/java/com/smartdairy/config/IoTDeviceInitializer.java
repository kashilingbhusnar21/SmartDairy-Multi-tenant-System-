package com.smartdairy.config;

import com.smartdairy.entity.IoTDevice;
import com.smartdairy.entity.IoTDevice.DeviceStatus;
import com.smartdairy.repository.IoTDeviceRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

/**
 * Seeds factory-provisioned IoT hardware keys into the database on startup
 * so both virtual simulators and physical ESP32 boxes can be claimed by dairy owners.
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class IoTDeviceInitializer {

    private static final List<String> DEFAULT_FACTORY_KEYS = List.of(
            "D360-BOX-001",
            "D360-BOX-002",
            "D360-BOX-003",
            "D360-BOX-004",
            "D360-BOX-005",
            "D360-BOX-006"
    );

    private final IoTDeviceRepository iotDeviceRepository;

    @Bean
    @Order(30)
    CommandLineRunner seedFactoryIoTDevices() {
        return args -> {
            int created = 0;
            for (String key : DEFAULT_FACTORY_KEYS) {
                if (!iotDeviceRepository.existsByDeviceKeyIgnoreCase(key)) {
                    iotDeviceRepository.save(IoTDevice.builder()
                            .deviceKey(key)
                            .deviceName("Dairy360 Box " + key.substring(key.length() - 3))
                            .status(DeviceStatus.UNCLAIMED)
                            .build());
                    created++;
                }
            }
            if (created > 0) {
                log.info("Seeded {} factory IoT device keys into iot_devices table.", created);
            }
        };
    }
}
