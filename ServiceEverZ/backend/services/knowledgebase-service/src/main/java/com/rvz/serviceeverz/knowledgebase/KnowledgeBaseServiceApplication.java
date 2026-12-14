package com.rvz.serviceeverz.knowledgebase;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

import java.util.TimeZone;
 
@SpringBootApplication
@EnableFeignClients
public class KnowledgeBaseServiceApplication {
    public static void main(String[] args) {
        // Store and return all timestamps in IST (must be set before Spring/Hibernate start)
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
        SpringApplication.run(KnowledgeBaseServiceApplication.class, args);
    }
}