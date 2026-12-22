package com.personalfinance;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;

/**
 * Shapes the generated document so that the TypeScript types match what the API really does.
 * springdoc lives in the test scope only, so it never runs in the application.
 */
@TestConfiguration(proxyBeanMethods = false)
public class OpenApiTestConfiguration {

    /**
     * Response properties that can be null, as {@code Schema.property}. springdoc does not see JSpecify's
     * {@code @Nullable}, so each one is listed here.
     */
    static final Set<String> NULLABLE = Set.of("TransactionResponse.settledOn", "TransactionResponse.ruleId",
            "RecurringRuleResponse.endsOn", "InvoiceResponse.paidOn", "InvoiceDetailResponse.paidOn");

    static {
        // Amounts travel as strings ("1234.56"), so they never become a floating point number.
        SpringDocUtils.getConfig().replaceWithSchema(BigDecimal.class, new StringSchema());
    }

    @Bean
    OpenApiCustomizer contractCustomizer() {
        return openApi -> {
            openApi.setServers(null);
            openApi.getComponents().getSchemas().forEach(OpenApiTestConfiguration::shape);
        };
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static void shape(String name, Schema schema) {
        Map<String, Schema> properties = schema.getProperties();
        if (properties == null) {
            return;
        }
        if (name.endsWith("Response")) {
            schema.setRequired(List.copyOf(properties.keySet()));
        }
        properties.forEach((property, propertySchema) -> {
            if (NULLABLE.contains(name + "." + property)) {
                allowNull(propertySchema);
            }
        });
    }

    private static void allowNull(Schema<?> schema) {
        var types = new LinkedHashSet<String>();
        if (schema.getTypes() != null) {
            types.addAll(schema.getTypes());
        }
        types.add("null");
        schema.setTypes(types);
    }
}
