package br.com.liberdadefamilia.ventures.internal;

import br.com.liberdadefamilia.shared.Money;
import br.com.liberdadefamilia.ventures.ExportedRecipeLine;
import br.com.liberdadefamilia.ventures.ExportedVenture;
import br.com.liberdadefamilia.ventures.ExportedVentureItem;
import br.com.liberdadefamilia.ventures.ExportedVentureProduct;
import br.com.liberdadefamilia.ventures.ExportedVentureStep;
import br.com.liberdadefamilia.ventures.ExportedVentureSupply;
import br.com.liberdadefamilia.ventures.VenturesExport;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Reads the projects, with their supplies, items, products, recipe lines and steps, for the data export. */
@Component
class JdbcVenturesExport implements VenturesExport {

    private static final String VENTURES = """
            select id, name, type, status, started_on, closed_on, period_kind, season_starts_on, season_ends_on,
                   currency, template_key, hourly_rate, card_fee_percent, target_margin_percent
            from ventures
            where workspace_id = :workspaceId
            """;

    private static final String SUPPLIES = """
            select venture_id, id, name, kind, unit, package_quantity, package_price, position
            from venture_supplies
            where workspace_id = :workspaceId
            order by position, id""";

    private static final String ITEMS = """
            select venture_id, id, kind, name, amount, currency, position
            from venture_cost_items
            where workspace_id = :workspaceId
            order by position, id""";

    private static final String PRODUCTS = """
            select venture_id, id, name, unit_variable_cost, unit_price, planned_units_month, currency, position,
                   cost_mode, recipe_yield, loss_percent, labour_minutes
            from venture_products
            where workspace_id = :workspaceId
            order by position, id""";

    private static final String RECIPE_LINES = """
            select product_id, supply_id, quantity, per, position
            from venture_recipe_lines
            where workspace_id = :workspaceId
            order by position, id""";

    private static final String STEPS = """
            select venture_id, id, title, position, done_at
            from venture_steps
            where workspace_id = :workspaceId
            order by position, id""";

    private final JdbcClient jdbc;

    JdbcVenturesExport(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<ExportedVenture> ventures(UUID workspaceId) {
        return assemble(
                workspaceId,
                jdbc.sql(VENTURES + "order by created_at, id")
                        .param("workspaceId", workspaceId)
                        .query(JdbcVenturesExport::head)
                        .list());
    }

    @Override
    public List<ExportedVenture> venturesCreatedBy(UUID workspaceId, UUID membershipId) {
        return assemble(
                workspaceId,
                jdbc.sql(VENTURES + "and created_by = :membershipId order by created_at, id")
                        .param("workspaceId", workspaceId)
                        .param("membershipId", membershipId)
                        .query(JdbcVenturesExport::head)
                        .list());
    }

    @Override
    public boolean anyStartedBy(UUID workspaceId, UUID membershipId) {
        return jdbc.sql("""
                        select exists (
                            select 1 from ventures
                            where workspace_id = :workspaceId and created_by = :membershipId
                              and started_on is not null
                              -- closing straight from planning writes closed_on = started_on; a project that was
                              -- active and closed the same day looks the same, and is left out too
                              and (status <> 'CLOSED' or closed_on > started_on))""")
                .param("workspaceId", workspaceId)
                .param("membershipId", membershipId)
                .query(Boolean.class)
                .single();
    }

    private List<ExportedVenture> assemble(UUID workspaceId, List<Head> heads) {
        if (heads.isEmpty()) {
            return List.of();
        }
        Map<UUID, Currency> currencies = new HashMap<>();
        heads.forEach(h -> currencies.put(h.id(), Currency.getInstance(h.currency())));

        Map<UUID, List<ExportedVentureSupply>> supplies = new HashMap<>();
        jdbc.sql(SUPPLIES).param("workspaceId", workspaceId).query(rs -> {
            UUID ventureId = rs.getObject("venture_id", UUID.class);
            Currency currency = currencies.get(ventureId);
            if (currency == null) {
                return;
            }
            supplies.computeIfAbsent(ventureId, id -> new ArrayList<>())
                    .add(new ExportedVentureSupply(
                            rs.getObject("id", UUID.class),
                            rs.getString("name"),
                            rs.getString("kind"),
                            rs.getString("unit"),
                            rs.getBigDecimal("package_quantity"),
                            Money.of(rs.getBigDecimal("package_price"), currency),
                            rs.getInt("position")));
        });

        Map<UUID, List<ExportedRecipeLine>> recipeLines = new HashMap<>();
        jdbc.sql(RECIPE_LINES).param("workspaceId", workspaceId).query(rs -> {
            recipeLines
                    .computeIfAbsent(rs.getObject("product_id", UUID.class), id -> new ArrayList<>())
                    .add(new ExportedRecipeLine(
                            rs.getObject("supply_id", UUID.class),
                            rs.getBigDecimal("quantity"),
                            rs.getString("per"),
                            rs.getInt("position")));
        });

        Map<UUID, List<ExportedVentureItem>> items = children(
                workspaceId,
                ITEMS,
                (rs, row) -> new ExportedVentureItem(
                        rs.getObject("id", UUID.class),
                        rs.getString("kind"),
                        rs.getString("name"),
                        money(rs, "amount"),
                        rs.getInt("position")));
        Map<UUID, List<ExportedVentureProduct>> products = children(workspaceId, PRODUCTS, (rs, row) -> {
            UUID productId = rs.getObject("id", UUID.class);
            return new ExportedVentureProduct(
                    productId,
                    rs.getString("name"),
                    money(rs, "unit_variable_cost"),
                    money(rs, "unit_price"),
                    rs.getInt("planned_units_month"),
                    rs.getInt("position"),
                    rs.getString("cost_mode"),
                    rs.getObject("recipe_yield", Integer.class),
                    rs.getBigDecimal("loss_percent"),
                    rs.getInt("labour_minutes"),
                    recipeLines.getOrDefault(productId, List.of()));
        });
        Map<UUID, List<ExportedVentureStep>> steps = children(workspaceId, STEPS, (rs, row) -> {
            Timestamp doneAt = rs.getTimestamp("done_at");
            return new ExportedVentureStep(
                    rs.getObject("id", UUID.class),
                    rs.getString("title"),
                    rs.getInt("position"),
                    doneAt == null ? null : doneAt.toInstant());
        });
        return heads.stream()
                .map(h -> new ExportedVenture(
                        h.id(),
                        h.name(),
                        h.type(),
                        h.status(),
                        h.startedOn(),
                        h.closedOn(),
                        h.periodKind(),
                        h.seasonStartsOn(),
                        h.seasonEndsOn(),
                        h.currency(),
                        h.templateKey(),
                        Money.of(h.hourlyRate(), currencies.get(h.id())),
                        h.cardFeePercent(),
                        h.targetMarginPercent(),
                        supplies.getOrDefault(h.id(), List.of()),
                        items.getOrDefault(h.id(), List.of()),
                        products.getOrDefault(h.id(), List.of()),
                        steps.getOrDefault(h.id(), List.of())))
                .toList();
    }

    /** The rows of a child table of the family, grouped by project, in the order of the query. */
    private <T> Map<UUID, List<T>> children(UUID workspaceId, String sql, RowMapper<T> mapper) {
        Map<UUID, List<T>> byVenture = new HashMap<>();
        jdbc.sql(sql).param("workspaceId", workspaceId).query(rs -> {
            byVenture
                    .computeIfAbsent(rs.getObject("venture_id", UUID.class), id -> new ArrayList<>())
                    .add(mapper.map(rs, rs.getRow()));
        });
        return byVenture;
    }

    @FunctionalInterface
    private interface RowMapper<T> {
        T map(ResultSet rs, int row) throws SQLException;
    }

    private record Head(
            UUID id,
            String name,
            String type,
            String status,
            @Nullable LocalDate startedOn,
            @Nullable LocalDate closedOn,
            String periodKind,
            @Nullable LocalDate seasonStartsOn,
            @Nullable LocalDate seasonEndsOn,
            String currency,
            @Nullable String templateKey,
            BigDecimal hourlyRate,
            BigDecimal cardFeePercent,
            BigDecimal targetMarginPercent) {}

    private static Head head(ResultSet rs, int row) throws SQLException {
        return new Head(
                rs.getObject("id", UUID.class),
                rs.getString("name"),
                rs.getString("type"),
                rs.getString("status"),
                rs.getObject("started_on", LocalDate.class),
                rs.getObject("closed_on", LocalDate.class),
                rs.getString("period_kind"),
                rs.getObject("season_starts_on", LocalDate.class),
                rs.getObject("season_ends_on", LocalDate.class),
                rs.getString("currency"),
                rs.getString("template_key"),
                rs.getBigDecimal("hourly_rate"),
                rs.getBigDecimal("card_fee_percent"),
                rs.getBigDecimal("target_margin_percent"));
    }

    private static Money money(ResultSet rs, String column) throws SQLException {
        return Money.of(rs.getBigDecimal(column), Currency.getInstance(rs.getString("currency")));
    }
}
