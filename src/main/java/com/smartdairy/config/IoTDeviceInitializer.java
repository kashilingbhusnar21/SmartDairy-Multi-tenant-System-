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
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Seeds factory-provisioned IoT hardware keys into the database on startup
 * so both virtual simulators and physical ESP32 boxes can be claimed by dairy owners.
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class IoTDeviceInitializer {

    private static final String CREATE_TABLE_SQL = """
            CREATE TABLE IF NOT EXISTS iot_devices (
                id BIGINT AUTO_INCREMENT PRIMARY KEY,
                device_key VARCHAR(64) NOT NULL UNIQUE,
                device_name VARCHAR(100),
                status VARCHAR(20) NOT NULL,
                admin_id BIGINT,
                claimed_at DATETIME(6),
                last_seen_at DATETIME(6),
                created_at DATETIME(6) NOT NULL,
                CONSTRAINT fk_iot_devices_admin FOREIGN KEY (admin_id) REFERENCES users(id)
            )
            """;

    private static final List<String> DEFAULT_FACTORY_KEYS = List.of(
            "D360-BOX-001",
            "D360-BOX-002",
            "D360-BOX-003",
            "D360-BOX-004",
            "D360-BOX-005",
            "D360-BOX-006"
    );

    private final IoTDeviceRepository iotDeviceRepository;
    private final JdbcTemplate jdbcTemplate;

    @Bean
    @Order(30)
    CommandLineRunner seedFactoryIoTDevices() {
        return args -> {
            jdbcTemplate.execute(CREATE_TABLE_SQL);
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
