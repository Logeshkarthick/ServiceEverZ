package com.rvz.serviceeverz;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.TimeZone;

@SpringBootApplication
@EnableFeignClients
@EnableAsync
@EnableScheduling
public class AssetServiceApplication {

	public static void main(String[] args) {
		// Store and return all timestamps in IST (must be set before Spring/Hibernate start)
		TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
		SpringApplication.run(AssetServiceApplication.class, args);
	}

}
