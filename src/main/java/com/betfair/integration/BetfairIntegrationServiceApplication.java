package com.betfair.integration;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import io.github.cdimascio.dotenv.Dotenv;

@SpringBootApplication
@EnableConfigurationProperties(BetfairProperties.class)
public class BetfairIntegrationServiceApplication {

    public static void main(String[] args) {

        Dotenv dotenv = Dotenv.configure()
        .directory("./")
        .ignoreIfMissing()
        .load();
    
        String password = dotenv.get("BETFAIR_PASSWORD");
        if (password != null) {
            System.setProperty("betfair.password", password);
        }
        SpringApplication.run(BetfairIntegrationServiceApplication.class, args);
    }
}
