
package com.employee.transport.config;

import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;

public class DriverServiceFeignConfig {

    @Bean
    public RequestInterceptor driverServiceRequestInterceptor(
            @Value("${security.internal.secret}") String internalSecret) {

        return requestTemplate ->
                requestTemplate.header(
                        "X-Internal-Service-Token",
                        internalSecret
                );
    }
}
