package com.modernbank.mcp_server.config;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ApplicationConfiguration {

    @Bean
    public RequestInterceptor headerPropagationInterceptor() {
        return new FeignHeaderPropagationInterceptor();
    }
}
