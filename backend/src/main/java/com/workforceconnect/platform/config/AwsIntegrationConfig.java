package com.workforceconnect.platform.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;

@Configuration
public class AwsIntegrationConfig {
    @Bean
    @ConditionalOnProperty(name="workforceconnect.aws.enabled",havingValue="true")
    SnsClient snsClient() { return SnsClient.builder().build(); }

    @Bean
    @ConditionalOnProperty(name="workforceconnect.aws.enabled",havingValue="true")
    SecretsManagerClient secretsManagerClient() { return SecretsManagerClient.builder().build(); }
}
