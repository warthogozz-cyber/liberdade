package br.com.liberdadefamilia.builder.internal;

import io.swagger.v3.oas.models.media.ComposedSchema;
import io.swagger.v3.oas.models.media.Schema;
import java.util.List;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Contract fixes for nullable object references in the Construtor OpenAPI schemas (Task 9). */
@Configuration(proxyBeanMethods = false)
class BuilderOpenApiConfig {

    private record NullableRef(String schema, String property) {}

    private static final List<NullableRef> NULLABLE_REFS = List.of(
            new NullableRef("BoardDefinition", "chart"),
            new NullableRef("VariableDef", "binding"),
            new NullableRef("VariableBinding", "snapshot"),
            new NullableRef("EvaluatedCell", "error"),
            new NullableRef("CreateBoardRequest", "definition"));

    @Bean
    OpenApiCustomizer builderNullableRefs() {
        return openApi -> {
            if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
                return;
            }
            for (NullableRef each : NULLABLE_REFS) {
                Schema<?> owner = openApi.getComponents().getSchemas().get(each.schema());
                if (owner == null || owner.getProperties() == null) {
                    continue;
                }
                Schema<?> property = owner.getProperties().get(each.property());
                if (property != null && property.get$ref() != null) {
                    Schema<?> wrapped = new ComposedSchema().allOf(List.of(new Schema<>().$ref(property.get$ref())));
                    wrapped.setNullable(true);
                    owner.getProperties().put(each.property(), wrapped);
                }
            }
        };
    }
}
