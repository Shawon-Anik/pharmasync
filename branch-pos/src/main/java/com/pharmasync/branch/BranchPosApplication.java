package com.pharmasync.branch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class BranchPosApplication {
    public static void main(String[] args) {
        SpringApplication.run(BranchPosApplication.class, args);
    }
}
