package com.atrz80.llmgateway;

import com.atrz80.llmgateway.config.GatewayProperties;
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
