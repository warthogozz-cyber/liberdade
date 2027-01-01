package br.com.liberdadefamilia.ventures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.support.TestIds;
import br.com.liberdadefamilia.support.TestLedger;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The V30 schema: status rules as CHECKs, family-scoped keys, cascade on the family, and the audit target. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class VenturesSchemaIT {

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestUsers users;

    @Autowired
    TestWorkspaces workspaces;

    @Autowired
    TestLedger ledger;

    private UUID workspaceId;
    private UUID memberId;

    @BeforeEach
    void family() {
        UUID owner = users.create("Ana Teste", "ana@example.com");
        workspaceId = workspaces.createFor(owner);
        memberId = workspaces.membershipOf(workspaceId, owner);
    }

    @Test
    void closedNeedsClosedOn() {
        assertThatThrownBy(() -> venture(workspaceId, "CLOSED", "2026-10-01", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatCode(() -> venture(workspaceId, "CLOSED", "2026-10-01", "2026-10-02"))
                .doesNotThrowAnyException();
    }

    @Test
    void activeNeedsStartedOn() {
        assertThatThrownBy(() -> venture(workspaceId, "ACTIVE", null, null))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatCode(() -> venture(workspaceId, "PLANNING", null, null)).doesNotThrowAnyException();
    }

    @Test
    void itemOfAnotherFamilyIsRefused() {
        UUID other = workspaces.createFor(users.create("Bia Teste", "bia@example.com"));
        UUID venture = venture(workspaceId, "PLANNING", null, null);

        assertThatThrownBy(() ->
                        jdbc.sql("""
                                insert into venture_cost_items (workspace_id, venture_id, kind, name, amount, currency, position)
                                values (:ws, :v, 'INITIAL', 'Fogao', 100, 'BRL', 0)""").param("ws", other).param("v", venture).update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deletingTheFamilyCascades() {
        UUID venture = venture(workspaceId, "PLANNING", null, null);
        jdbc.sql("""
                        insert into venture_cost_items (workspace_id, venture_id, kind, name, amount, currency, position)
                        values (:ws, :v, 'INITIAL', 'Fogao', 100, 'BRL', 0)""").param("ws", workspaceId).param("v", venture).update();
        jdbc.sql("""
                        insert into venture_products
                            (workspace_id, venture_id, name, unit_variable_cost, unit_price, planned_units_month, currency, position)
                        values (:ws, :v, 'Bolo', 5, 20, 30, 'BRL', 0)""").param("ws", workspaceId).param("v", venture).update();
        jdbc.sql("insert into venture_steps (workspace_id, venture_id, title, position) values (:ws, :v, 'Testar', 0)")
                .param("ws", workspaceId)
                .param("v", venture)
                .update();

        jdbc.sql("delete from workspaces where id = :ws")
                .param("ws", workspaceId)
                .update();

        for (String table : List.of("ventures", "venture_cost_items", "venture_products", "venture_steps")) {
            assertThat(jdbc.sql("select count(*) from " + table + " where workspace_id = :ws")
                            .param("ws", workspaceId)
                            .query(Long.class)
                            .single())
                    .as(table)
                    .isZero();
        }
    }

    @Test
    void auditAcceptsVenture() {
        for (String type : List.of(
                "USER",
                "MEMBERSHIP",
                "INVITATION",
                "WORKSPACE",
                "MODULE",
                "CONSENT",
                "ORDER",
                "PLAN",
                "RECURRING_RULE",
                "GOAL",
                "ACCOUNT",
                "VENTURE")) {
            assertThatCode(() -> jdbc.sql("insert into audit_events (action, target_type) values ('TEST', :t)")
                            .param("t", type)
                            .update())
                    .as(type)
                    .doesNotThrowAnyException();
        }
        assertThatThrownBy(() -> jdbc.sql("insert into audit_events (action, target_type) values ('TEST', 'NOPE')")
                        .update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void existingProjectGetsTheDefaults() {
        UUID venture = venture(workspaceId, "PLANNING", null, null);
        UUID product = product(workspaceId, venture, "Bolo");

        var project = jdbc.sql("""
                        select hourly_rate, card_fee_percent, target_margin_percent
                        from ventures where id = :v""")
                .param("v", venture)
                .query((rs, row) -> List.of(
                        rs.getBigDecimal("hourly_rate"),
                        rs.getBigDecimal("card_fee_percent"),
                        rs.getBigDecimal("target_margin_percent")))
                .single();
        assertThat(project.get(0)).isEqualByComparingTo("0");
        assertThat(project.get(1)).isEqualByComparingTo("0");
        assertThat(project.get(2)).isEqualByComparingTo("50");

        var prod = jdbc.sql("""
                        select cost_mode, recipe_yield, loss_percent, labour_minutes
                        from venture_products where id = :p""")
                .param("p", product)
                .query((rs, row) -> List.of(
                        rs.getString("cost_mode"),
                        rs.getObject("recipe_yield") == null ? "null" : rs.getString("recipe_yield"),
                        rs.getBigDecimal("loss_percent"),
                        rs.getInt("labour_minutes")))
                .single();
        assertThat(prod.get(0)).isEqualTo("MANUAL");
        assertThat(prod.get(1)).isEqualTo("null");
        assertThat((java.math.BigDecimal) prod.get(2)).isEqualByComparingTo("5");
        assertThat(prod.get(3)).isEqualTo(0);
    }

    @Test
    void supplyNameIsUniqueIgnoringCase() {
        UUID ventureA = venture(workspaceId, "PLANNING", null, null);
        UUID ventureB = venture(workspaceId, "PLANNING", null, null);
        supply(workspaceId, ventureA, "Manteiga");

        assertThatThrownBy(() -> supply(workspaceId, ventureA, "manteiga"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatCode(() -> supply(workspaceId, ventureB, "manteiga")).doesNotThrowAnyException();
    }

    @Test
    void lineWithSupplyOfAnotherProjectIsRefused() {
        UUID ventureA = venture(workspaceId, "PLANNING", null, null);
        UUID ventureB = venture(workspaceId, "PLANNING", null, null);
        UUID productA = product(workspaceId, ventureA, "Chocotone");
        UUID supplyB = supply(workspaceId, ventureB, "Manteiga");

        assertThatThrownBy(() -> recipeLine(workspaceId, ventureA, productA, supplyB))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void supplyInUseCannotBeDeleted() {
        UUID venture = venture(workspaceId, "PLANNING", null, null);
        UUID product = product(workspaceId, venture, "Chocotone");
        UUID supply = supply(workspaceId, venture, "Manteiga");
        recipeLine(workspaceId, venture, product, supply);

        assertThatThrownBy(() -> jdbc.sql("delete from venture_supplies where id = :s")
                        .param("s", supply)
                        .update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deletingTheProductDeletesItsLines() {
        UUID venture = venture(workspaceId, "PLANNING", null, null);
        UUID product = product(workspaceId, venture, "Chocotone");
        UUID supply = supply(workspaceId, venture, "Manteiga");
        recipeLine(workspaceId, venture, product, supply);

        jdbc.sql("delete from venture_products where id = :p")
                .param("p", product)
                .update();

        long count = jdbc.sql("select count(*) from venture_recipe_lines where product_id = :p")
                .param("p", product)
                .query(Long.class)
                .single();
        assertThat(count).isZero();
    }

    @Test
    void deletingTheFamilyCascadesToSuppliesAndLines() {
        UUID venture = venture(workspaceId, "PLANNING", null, null);
        UUID product = product(workspaceId, venture, "Chocotone");
        UUID supply = supply(workspaceId, venture, "Manteiga");
        recipeLine(workspaceId, venture, product, supply);

        jdbc.sql("delete from workspaces where id = :ws")
                .param("ws", workspaceId)
                .update();

        for (String table : List.of(
                "ventures",
                "venture_cost_items",
                "venture_products",
                "venture_steps",
                "venture_supplies",
                "venture_recipe_lines")) {
            assertThat(jdbc.sql("select count(*) from " + table + " where workspace_id = :ws")
                            .param("ws", workspaceId)
                            .query(Long.class)
                            .single())
                    .as(table)
                    .isZero();
        }
    }

    @Test
    void checksHoldTheLimits() {
        UUID venture = venture(workspaceId, "PLANNING", null, null);
        UUID product = product(workspaceId, venture, "Chocotone");

        assertThatThrownBy(() -> jdbc.sql("update ventures set card_fee_percent = 20.1 where id = :v")
                        .param("v", venture)
                        .update())
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.sql("update ventures set target_margin_percent = 90.1 where id = :v")
                        .param("v", venture)
                        .update())
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.sql("update venture_products set loss_percent = 50.1 where id = :p")
                        .param("p", product)
                        .update())
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.sql("update venture_products set recipe_yield = 0 where id = :p")
                        .param("p", product)
                        .update())
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.sql("""
                        insert into venture_supplies
                            (workspace_id, venture_id, name, kind, unit, package_quantity, package_price, position)
                        values (:ws, :v, 'Farinha', 'INGREDIENT', 'G', 0, 6.00, 0)""")
                        .param("ws", workspaceId)
                        .param("v", venture)
                        .update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void existingMonthlyProjectGetsDefaults() {
        UUID venture = venture(workspaceId, "PLANNING", null, null);

        var row = jdbc.sql("""
                        select period_kind, season_starts_on, season_ends_on
                        from ventures where id = :v""")
                .param("v", venture)
                .query((rs, i) -> List.of(
                        rs.getString("period_kind"),
                        rs.getObject("season_starts_on") == null ? "null" : rs.getString("season_starts_on"),
                        rs.getObject("season_ends_on") == null ? "null" : rs.getString("season_ends_on")))
                .single();

        assertThat(row.get(0)).isEqualTo("MONTHLY");
        assertThat(row.get(1)).isEqualTo("null");
        assertThat(row.get(2)).isEqualTo("null");
    }

    @Test
    void seasonSpanLimitAllows366AndRefuses367() {
        assertThatCode(() -> seasonVenture(workspaceId, "SEASON", "2026-01-01", "2027-01-02"))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> seasonVenture(workspaceId, "SEASON", "2026-01-01", "2027-01-03"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> seasonVenture(workspaceId, "SEASON", "2026-12-24", "2026-11-01"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void monthlyRejectsSeasonDatesAndSeasonRequiresThem() {
        assertThatThrownBy(() -> seasonVenture(workspaceId, "MONTHLY", "2026-11-01", "2026-12-24"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> seasonVenture(workspaceId, "SEASON", null, "2026-12-24"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> seasonVenture(workspaceId, "SEASON", "2026-11-01", null))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void saleRequiresIncomeAndValidQuantity() {
        UUID account = ledger.walletOf(workspaceId);
        UUID incomeCat = ledger.categoryOf(workspaceId, "INCOME", "Salário");
        UUID expenseCat = ledger.categoryOf(workspaceId, "EXPENSE", "Mercado");
        UUID venture = venture(workspaceId, "ACTIVE", "2026-10-01", null);
        UUID product = product(workspaceId, venture, "Chocotone");

        assertThatThrownBy(() -> saleTx(workspaceId, account, incomeCat, "INCOME", venture, product, 0))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("transactions_quantity_income");
        assertThatThrownBy(() -> saleTx(workspaceId, account, incomeCat, "INCOME", venture, product, 100_001))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("transactions_quantity_income");
        assertThatThrownBy(() -> saleTx(workspaceId, account, expenseCat, "EXPENSE", venture, null, 2))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("transactions_quantity_income");
        assertThatThrownBy(() -> saleTx(workspaceId, account, expenseCat, "EXPENSE", venture, product, null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("transactions_venture_product_kind");
        assertThatThrownBy(() -> saleTx(workspaceId, account, incomeCat, "INCOME", null, product, 2))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("transactions_venture_product_kind");
        assertThatCode(() -> saleTx(workspaceId, account, incomeCat, "INCOME", venture, product, 1))
                .doesNotThrowAnyException();
        assertThatCode(() -> saleTx(workspaceId, account, incomeCat, "INCOME", venture, product, 100_000))
                .doesNotThrowAnyException();
    }

    @Test
    void saleProductMustBelongToSameVentureAndFamily() {
        UUID account = ledger.walletOf(workspaceId);
        UUID incomeCat = ledger.categoryOf(workspaceId, "INCOME", "Salário");
        UUID ventureA = venture(workspaceId, "ACTIVE", "2026-10-01", null);
        UUID ventureB = venture(workspaceId, "ACTIVE", "2026-10-01", null);
        UUID productB = product(workspaceId, ventureB, "Panetone");

        assertThatThrownBy(() -> saleTx(workspaceId, account, incomeCat, "INCOME", ventureA, productB, 2))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("transactions_venture_product_fkey");

        UUID otherOwner = users.create("Bia Teste", "bia@example.com");
        UUID otherWs = workspaces.createFor(otherOwner);
        UUID otherVenture = venture(otherWs, "ACTIVE", "2026-10-01", null);
        UUID otherProduct = product(otherWs, otherVenture, "Bolo");

        assertThatThrownBy(() -> saleTx(workspaceId, account, incomeCat, "INCOME", ventureA, otherProduct, 2))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("transactions_venture_product_fkey");
    }

    @Test
    void deletingProductSetsNullAndKeepsQuantity() {
        UUID account = ledger.walletOf(workspaceId);
        UUID incomeCat = ledger.categoryOf(workspaceId, "INCOME", "Salário");
        UUID venture = venture(workspaceId, "ACTIVE", "2026-10-01", null);
        UUID product = product(workspaceId, venture, "Chocotone");
        UUID tx = saleTx(workspaceId, account, incomeCat, "INCOME", venture, product, 3);

        jdbc.sql("delete from venture_products where id = :p")
                .param("p", product)
                .update();

        var row = jdbc.sql("select venture_id, venture_product_id, quantity from transactions where id = :id")
                .param("id", tx)
                .query((rs, i) -> List.of(
                        rs.getObject("venture_id") == null ? "null" : rs.getString("venture_id"),
                        rs.getObject("venture_product_id") == null ? "null" : rs.getString("venture_product_id"),
                        rs.getInt("quantity")))
                .single();
        assertThat(row.get(0)).isEqualTo(venture.toString());
        assertThat(row.get(1)).isEqualTo("null");
        assertThat(row.get(2)).isEqualTo(3);
    }

    @Test
    void deletingVentureClearsBothIdsAndKeepsQuantity() {
        UUID account = ledger.walletOf(workspaceId);
        UUID incomeCat = ledger.categoryOf(workspaceId, "INCOME", "Salário");
        UUID venture = venture(workspaceId, "ACTIVE", "2026-10-01", null);
        UUID product = product(workspaceId, venture, "Chocotone");
        UUID tx = saleTx(workspaceId, account, incomeCat, "INCOME", venture, product, 3);

        assertThatCode(() -> jdbc.sql("delete from ventures where id = :v")
                        .param("v", venture)
                        .update())
                .doesNotThrowAnyException();

        var row = jdbc.sql("select venture_id, venture_product_id, quantity from transactions where id = :id")
                .param("id", tx)
                .query((rs, i) -> List.of(
                        rs.getObject("venture_id") == null ? "null" : rs.getString("venture_id"),
                        rs.getObject("venture_product_id") == null ? "null" : rs.getString("venture_product_id"),
                        rs.getInt("quantity")))
                .single();
        assertThat(row.get(0)).isEqualTo("null");
        assertThat(row.get(1)).isEqualTo("null");
        assertThat(row.get(2)).isEqualTo(3);
    }

    private UUID saleTx(
            UUID ws,
            UUID account,
            UUID category,
            String kind,
            @Nullable UUID venture,
            @Nullable UUID product,
            @Nullable Integer qty) {
        UUID id = TestIds.v7();
        return jdbc.sql("""
                        insert into transactions
                            (id, workspace_id, kind, amount, currency, occurred_on, account_id, category_id,
                             member_id, created_by, venture_id, venture_product_id, quantity)
                        values (:id, :ws, :kind, 99.00, 'BRL', date '2026-11-05', :account, :category,
                                :member, :member, :venture, :product, :qty)
                        returning id""")
                .param("id", id)
                .param("ws", ws)
                .param("kind", kind)
                .param("account", account)
                .param("category", category)
                .param("member", memberId)
                .param("venture", venture)
                .param("product", product)
                .param("qty", qty)
                .query(UUID.class)
                .single();
    }

    private UUID seasonVenture(UUID ws, String periodKind, String startsOn, String endsOn) {
        return jdbc.sql("""
                        insert into ventures
                            (workspace_id, name, type, status, currency, period_kind, season_starts_on, season_ends_on)
                        values (:ws, 'Doces', 'FOOD', 'PLANNING', 'BRL', :period, cast(:starts as date), cast(:ends as date))
                        returning id""")
                .param("ws", ws)
                .param("period", periodKind)
                .param("starts", startsOn)
                .param("ends", endsOn)
                .query(UUID.class)
                .single();
    }

    private UUID venture(UUID ws, String status, String startedOn, String closedOn) {
        return jdbc.sql("""
                        insert into ventures (workspace_id, name, type, status, started_on, closed_on, currency)
                        values (:ws, 'Marmitas', 'FOOD', :status, cast(:started as date), cast(:closed as date), 'BRL')
                        returning id""")
                .param("ws", ws)
                .param("status", status)
                .param("started", startedOn)
                .param("closed", closedOn)
                .query(UUID.class)
                .single();
    }

    private UUID product(UUID ws, UUID venture, String name) {
        return jdbc.sql("""
                        insert into venture_products
                            (workspace_id, venture_id, name, unit_variable_cost, unit_price, planned_units_month, currency, position)
                        values (:ws, :v, :name, 5, 20, 30, 'BRL', 0)
                        returning id""")
                .param("ws", ws)
                .param("v", venture)
                .param("name", name)
                .query(UUID.class)
                .single();
    }

    private UUID supply(UUID ws, UUID venture, String name) {
        return jdbc.sql("""
                        insert into venture_supplies
                            (workspace_id, venture_id, name, kind, unit, package_quantity, package_price, position)
                        values (:ws, :v, :name, 'INGREDIENT', 'G', 500, 29.90, 0)
                        returning id""")
                .param("ws", ws)
                .param("v", venture)
                .param("name", name)
                .query(UUID.class)
                .single();
    }

    private void recipeLine(UUID ws, UUID venture, UUID product, UUID supply) {
        jdbc.sql("""
                        insert into venture_recipe_lines
                            (workspace_id, venture_id, product_id, supply_id, quantity, per, position)
                        values (:ws, :v, :p, :s, 250, 'BATCH', 0)""")
                .param("ws", ws)
                .param("v", venture)
                .param("p", product)
                .param("s", supply)
                .update();
    }
}
