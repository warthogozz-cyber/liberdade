package br.com.liberdadefamilia.markets.internal;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The family's {@code shopping_list_templates} and {@code shopping_list_template_items}. */
@Component
class ShoppingListTemplateRepository {

    private final JdbcClient jdbc;

    ShoppingListTemplateRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    record TemplateHeader(UUID id, String name, Instant createdAt, Instant updatedAt) {}

    record TemplateItemRow(
            UUID templateId, UUID productId, String name, String unit, BigDecimal quantity, int position) {}

    record TemplateRow(UUID id, String name, Instant createdAt, Instant updatedAt, List<TemplateItemRow> items) {}

    record NewItem(UUID productId, BigDecimal quantity, int position) {}

    List<TemplateRow> findAll(UUID workspaceId) {
        List<TemplateHeader> headers = jdbc.sql("""
                        select id, name, created_at, updated_at
                        from shopping_list_templates
                        where workspace_id = :ws
                        order by lower(btrim(name)), id""")
                .param("ws", workspaceId)
                .query(ShoppingListTemplateRepository::headerRow)
                .list();
        if (headers.isEmpty()) {
            return List.of();
        }
        List<TemplateItemRow> items = jdbc.sql("""
                        select i.template_id, i.product_id, p.name, p.unit, i.quantity, i.position
                        from shopping_list_template_items i
                        join products p on p.workspace_id = i.workspace_id and p.id = i.product_id
                        where i.workspace_id = :ws
                        order by i.template_id, i.position, i.id""")
                .param("ws", workspaceId)
                .query(ShoppingListTemplateRepository::itemRow)
                .list();
        Map<UUID, List<TemplateItemRow>> byTemplate = new LinkedHashMap<>();
        for (TemplateItemRow item : items) {
            byTemplate
                    .computeIfAbsent(item.templateId(), id -> new ArrayList<>())
                    .add(item);
        }
        return headers.stream()
                .map(h -> new TemplateRow(
                        h.id(),
                        h.name(),
                        h.createdAt(),
                        h.updatedAt(),
                        List.copyOf(byTemplate.getOrDefault(h.id(), List.of()))))
                .toList();
    }

    Optional<TemplateRow> findById(UUID workspaceId, UUID id) {
        Optional<TemplateHeader> header = jdbc.sql("""
                        select id, name, created_at, updated_at
                        from shopping_list_templates
                        where workspace_id = :ws and id = :id""")
                .param("ws", workspaceId)
                .param("id", id)
                .query(ShoppingListTemplateRepository::headerRow)
                .optional();
        if (header.isEmpty()) {
            return Optional.empty();
        }
        List<TemplateItemRow> items = jdbc.sql("""
                        select i.template_id, i.product_id, p.name, p.unit, i.quantity, i.position
                        from shopping_list_template_items i
                        join products p on p.workspace_id = i.workspace_id and p.id = i.product_id
                        where i.workspace_id = :ws and i.template_id = :id
                        order by i.position, i.id""")
                .param("ws", workspaceId)
                .param("id", id)
                .query(ShoppingListTemplateRepository::itemRow)
                .list();
        TemplateHeader h = header.get();
        return Optional.of(new TemplateRow(h.id(), h.name(), h.createdAt(), h.updatedAt(), List.copyOf(items)));
    }

    int count(UUID workspaceId) {
        return jdbc.sql("select count(*) from shopping_list_templates where workspace_id = :ws")
                .param("ws", workspaceId)
                .query(Integer.class)
                .single();
    }

    boolean existsByName(UUID workspaceId, String name, @Nullable UUID excludeId) {
        if (excludeId == null) {
            return jdbc.sql("""
                            select exists (
                                select 1 from shopping_list_templates
                                where workspace_id = :ws and lower(btrim(name)) = lower(btrim(:name)))""")
                    .param("ws", workspaceId)
                    .param("name", name)
                    .query(Boolean.class)
                    .single();
        }
        return jdbc.sql("""
                        select exists (
                            select 1 from shopping_list_templates
                            where workspace_id = :ws and lower(btrim(name)) = lower(btrim(:name))
                              and id <> :excludeId)""")
                .param("ws", workspaceId)
                .param("name", name)
                .param("excludeId", excludeId)
                .query(Boolean.class)
                .single();
    }

    UUID create(UUID workspaceId, String name, UUID membershipId) {
        return jdbc.sql("""
                        insert into shopping_list_templates (workspace_id, name, created_by)
                        values (:ws, :name, :by)
                        returning id""")
                .param("ws", workspaceId)
                .param("name", name)
                .param("by", membershipId)
                .query(UUID.class)
                .single();
    }

    void updateName(UUID workspaceId, UUID id, String name) {
        jdbc.sql("""
                        update shopping_list_templates
                        set name = :name, updated_at = now()
                        where workspace_id = :ws and id = :id""")
                .param("ws", workspaceId)
                .param("id", id)
                .param("name", name)
                .update();
    }

    void touch(UUID workspaceId, UUID id) {
        jdbc.sql("update shopping_list_templates set updated_at = now() where workspace_id = :ws and id = :id")
                .param("ws", workspaceId)
                .param("id", id)
                .update();
    }

    void replaceItems(UUID workspaceId, UUID templateId, List<NewItem> items) {
        jdbc.sql("delete from shopping_list_template_items where workspace_id = :ws and template_id = :tpl")
                .param("ws", workspaceId)
                .param("tpl", templateId)
                .update();
        for (NewItem item : items) {
            jdbc.sql("""
                            insert into shopping_list_template_items
                                (workspace_id, template_id, product_id, quantity, position)
                            values (:ws, :tpl, :product, :quantity, :position)""")
                    .param("ws", workspaceId)
                    .param("tpl", templateId)
                    .param("product", item.productId())
                    .param("quantity", item.quantity())
                    .param("position", item.position())
                    .update();
        }
    }

    boolean delete(UUID workspaceId, UUID id) {
        return jdbc.sql("delete from shopping_list_templates where workspace_id = :ws and id = :id")
                        .param("ws", workspaceId)
                        .param("id", id)
                        .update()
                > 0;
    }

    int insertListItemIfAbsent(UUID workspaceId, UUID productId, BigDecimal quantity, UUID membershipId) {
        return jdbc.sql("""
                        insert into shopping_list_items (workspace_id, product_id, quantity, position, created_by)
                        values (:ws, :product, :quantity,
                                (select coalesce(max(position) + 1, 0)
                                 from shopping_list_items where workspace_id = :ws), :by)
                        on conflict (workspace_id, product_id) do nothing""")
                .param("ws", workspaceId)
                .param("product", productId)
                .param("quantity", quantity)
                .param("by", membershipId)
                .update();
    }

    private static TemplateHeader headerRow(ResultSet rs, int n) throws SQLException {
        return new TemplateHeader(
                rs.getObject("id", UUID.class),
                rs.getString("name"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }

    private static TemplateItemRow itemRow(ResultSet rs, int n) throws SQLException {
        return new TemplateItemRow(
                rs.getObject("template_id", UUID.class),
                rs.getObject("product_id", UUID.class),
                rs.getString("name"),
                rs.getString("unit"),
                rs.getBigDecimal("quantity"),
                rs.getInt("position"));
    }
}
