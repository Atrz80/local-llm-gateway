package com.arengineering.llmgateway;

import com.arengineering.llmgateway.config.GatewayProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(GatewayProperties.class)
public class LocalLlmGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(LocalLlmGatewayApplication.class, args);
    }
}
