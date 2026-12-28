package com.blockparty.toys;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ToysApplication {
    public static void main(String[] args) {
        SpringApplication.run(ToysApplication.class, args);
    }
}
