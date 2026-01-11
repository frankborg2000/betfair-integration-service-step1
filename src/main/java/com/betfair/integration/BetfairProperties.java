package com.betfair.integration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "betfair")
public class BetfairProperties {

    /**
     * Betfair application key used as X-Application header.
     */
    private String appKey;

    /**
     * Betfair username used for integration tests and default login.
     */
    private String username;

    /**
     * Betfair password used for integration tests and default login.
     */
    @Value("${betfair.password}")
    private String password;
    
    public String getAppKey() {
        return appKey;
    }

    public void setAppKey(String appKey) {
        this.appKey = appKey;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}
