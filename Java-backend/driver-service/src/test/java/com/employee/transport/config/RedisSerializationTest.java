package com.employee.transport.config;

import com.employee.transport.entity.Driver;
import com.fasterxml.jackson.annotation.JsonAutoDetect;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import tools.jackson.databind.jsontype.PolymorphicTypeValidator;

import static org.junit.jupiter.api.Assertions.*;

class RedisSerializationTest {

    @Test
    void genericJacksonSerializerRoundTripsEntityWithPrivateNoSetterId() {
        PolymorphicTypeValidator ptv = BasicPolymorphicTypeValidator.builder()
                .allowIfSubType("com.employee.transport.")
                .allowIfSubType("java.util.")
                .allowIfSubType("java.time.")
                .build();

        GenericJacksonJsonRedisSerializer serializer = GenericJacksonJsonRedisSerializer.builder()
                .enableDefaultTyping(ptv)
                .enableSpringCacheNullValueSupport()
                .customize(builder -> builder.changeDefaultVisibility(
                        vc -> vc.withFieldVisibility(JsonAutoDetect.Visibility.ANY)))
                .build();

        Driver driver = new Driver();
        ReflectionTestUtils.setField(driver, "id", 77L);
        driver.setDriverCode("DRV-77");
        driver.setFullName("Vikram");
        driver.setPhone("9876543210");
        driver.setLicenseNumber("DL-77");
        driver.setActive(true);

        byte[] bytes = serializer.serialize(driver);
        Driver restored = serializer.deserialize(bytes, Driver.class);

        assertNotNull(restored);
        assertEquals(77L, restored.getId());
        assertEquals("DRV-77", restored.getDriverCode());
        assertEquals("Vikram", restored.getFullName());
        assertTrue(restored.isActive());
    }
}
