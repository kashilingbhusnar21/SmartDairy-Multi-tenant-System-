package com.smartdairy.repository;

import com.smartdairy.entity.IoTDevice;
import com.smartdairy.entity.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IoTDeviceRepository extends JpaRepository<IoTDevice, Long> {

    Optional<IoTDevice> findByDeviceKeyIgnoreCase(String deviceKey);

    List<IoTDevice> findByAdminOrderByClaimedAtDesc(User admin);

    Optional<IoTDevice> findByIdAndAdmin(Long id, User admin);

    boolean existsByDeviceKeyIgnoreCase(String deviceKey);
}
