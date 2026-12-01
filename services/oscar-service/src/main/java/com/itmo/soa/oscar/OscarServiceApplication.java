package com.itmo.soa.oscar;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class OscarServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(OscarServiceApplication.class, args);
    }
}
