package com.procureflow.employee;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@Configuration
public class EmployeeConfiguration {
    @Bean
    BCryptPasswordEncoder employeePasswordEncoder() { return new BCryptPasswordEncoder(); }
}
