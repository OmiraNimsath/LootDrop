package com.omiranimsath.lootdrop;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan // binds every @ConfigurationProperties record, such as SteamProperties
public class LootDropApplication {

    public static void main(String[] args) {
        SpringApplication.run(LootDropApplication.class, args);
    }
}
