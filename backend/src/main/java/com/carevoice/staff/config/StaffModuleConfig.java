package com.carevoice.staff.config;

import com.carevoice.client.contract.ClientDirectory;
import com.carevoice.shared.application.port.TransactionRunner;
import com.carevoice.staff.application.service.StaffService;
import com.carevoice.staff.domain.repository.AideRepository;
import com.carevoice.staff.domain.repository.CareEndedClients;
import com.carevoice.staff.domain.repository.NurseRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the staff module. The same bean is the module's published StaffDirectory. */
@Configuration(proxyBeanMethods = false)
class StaffModuleConfig {

    @Bean
    StaffService staffService(AideRepository aides, NurseRepository nurses, CareEndedClients careEnded,
                              ClientDirectory clients, TransactionRunner tx) {
        return new StaffService(aides, nurses, careEnded, clients, tx);
    }
}
