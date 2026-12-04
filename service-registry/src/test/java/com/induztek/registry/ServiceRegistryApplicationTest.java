package com.induztek.registry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.netflix.eureka.registry.PeerAwareInstanceRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

/** El registro Eureka debe arrancar como servidor y no registrarse a sí mismo. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ServiceRegistryApplicationTest {
    @Autowired
    ApplicationContext context;

    @Test
    void eurekaServerStartsWithItsInstanceRegistry() {
        assertNotNull(context.getBean(PeerAwareInstanceRegistry.class));
        assertEquals("service-registry", context.getEnvironment().getProperty("spring.application.name"));
        assertEquals("false", context.getEnvironment().getProperty("eureka.client.register-with-eureka"));
    }
}
