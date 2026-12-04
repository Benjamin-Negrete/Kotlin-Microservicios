package com.induztek.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.RouteDefinition;
import org.springframework.cloud.gateway.route.RouteDefinitionLocator;

/** Verifica que el gateway enruta cada prefijo al servicio correcto, descubriéndolo en Eureka (lb://). */
@SpringBootTest(properties = {"eureka.client.enabled=false", "spring.cloud.discovery.enabled=false"})
class GatewayRoutesTest {
    @Autowired
    RouteDefinitionLocator locator;

    private Map<String, RouteDefinition> routes() {
        List<RouteDefinition> all = locator.getRouteDefinitions().collectList().block();
        assertNotNull(all);
        return all.stream().collect(Collectors.toMap(RouteDefinition::getId, Function.identity()));
    }

    @Test
    void businessRoutesAreResolvedThroughEureka() {
        Map<String, RouteDefinition> routes = routes();

        assertEquals("lb://identity-service", routes.get("identity-service").getUri().toString());
        assertEquals("lb://roles-service", routes.get("roles-service").getUri().toString());
        assertEquals("lb://catalog-service", routes.get("catalog-service").getUri().toString());
        assertEquals("lb://operations-service", routes.get("operations-service").getUri().toString());
        assertEquals("lb://operations-service", routes.get("operations-equipment-tests").getUri().toString());
    }

    @Test
    void openApiRoutesAreResolvedThroughEureka() {
        Map<String, RouteDefinition> routes = routes();

        assertEquals("lb://identity-service", routes.get("identity-openapi").getUri().toString());
        assertEquals("lb://notifications-service", routes.get("notifications-openapi").getUri().toString());
    }

    @Test
    void internalEndpointsAreBlockedFromOutside() {
        RouteDefinition blocked = routes().get("block-internal-endpoints");

        assertNotNull(blocked);
        assertTrue(blocked.getPredicates().toString().contains("/internal/**"));
        assertTrue(blocked.getFilters().toString().contains("404"));
    }
}
