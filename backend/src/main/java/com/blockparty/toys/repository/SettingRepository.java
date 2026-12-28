package com.blockparty.toys.repository;

import com.blockparty.toys.model.Setting;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SettingRepository extends JpaRepository<Setting, String> {}
