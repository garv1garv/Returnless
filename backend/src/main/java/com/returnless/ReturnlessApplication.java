package com.returnless;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ReturnlessApplication {
    public static void main(String[] args) {
        SpringApplication.run(ReturnlessApplication.class, args);
    }
}
