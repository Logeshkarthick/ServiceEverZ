package com.serviceeverz.authservice.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.serviceeverz.authservice.entity.SupportLogin;

public interface SupportLoginRepository extends JpaRepository<SupportLogin, Long> {
	
}
