package br.com.liberdadefamilia.builder.internal;

import io.swagger.v3.oas.models.media.ComposedSchema;
import io.swagger.v3.oas.models.media.Schema;
import java.util.List;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Contract fixes for nullable object references and domain scalar properties in Construtor OpenAPI schemas. */
@Configuration(proxyBeanMethods = false)
class BuilderOpenApiConfig {

    private record Prop(String schema, String property) {}

    private static final List<Prop> NULLABLE_REFS = List.of(
            new Prop("BoardDefinition", "chart"),
            new Prop("VariableDef", "binding"),
            new Prop("VariableBinding", "snapshot"),
            new Prop("EvaluatedCell", "error"),
            new Prop("CreateBoardRequest", "definition"));

    private static final List<Prop> NULLABLE_SCALARS = List.of(
            new Prop("VariableDef", "value"),
            new Prop("VariableDef", "formula"),
            new Prop("VariableBinding", "fallbackValue"),
            new Prop("BindingSnapshot", "value"),
            new Prop("BindingSnapshot", "referenceDate"),
            new Prop("BindingSnapshot", "sourceName"),
            new Prop("BindingSnapshot", "sourceUrl"),
            new Prop("BindingSnapshot", "updatedAt"),
            new Prop("ColumnDef", "formula"),
            new Prop("ColumnDef", "format"),
            new Prop("EvaluatedCell", "raw"),
            new Prop("EvaluatedCell", "formatted"));

    @Bean
    OpenApiCustomizer builderNullableRefs() {
        return openApi -> {
            if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
                return;
            }
            var schemas = openApi.getComponents().getSchemas();
            for (Prop each : NULLABLE_REFS) {
                Schema<?> owner = schemas.get(each.schema());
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
            for (Prop each : NULLABLE_SCALARS) {
                Schema<?> owner = schemas.get(each.schema());
                if (owner == null || owner.getProperties() == null) {
                    continue;
                }
                Schema<?> property = owner.getProperties().get(each.property());
                if (property != null) {
                    property.setNullable(true);
                }
            }
        };
    }
}
