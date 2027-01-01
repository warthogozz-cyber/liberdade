package br.com.liberdadefamilia.markets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import br.com.liberdadefamilia.workspace.Role;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The V50 schema: reusable shopping list templates, items, case-insensitive name uniqueness and cascades. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ShoppingListTemplatesSchemaIT {

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestUsers users;

    @Autowired
    TestWorkspaces workspaces;

    private UUID ws;

    @BeforeEach
    void family() {
        ws = workspaces.createFor(users.create("Ana Teste", "ana@example.com"));
    }

    @Test
    void templateNameUniqueIgnoringCaseAndTrim() {
        UUID other = workspaces.createFor(users.create("Bia Teste", "bia@example.com"));
        template(ws, " Compra do mês ", null);

        assertThatThrownBy(() -> template(ws, "compra do mês", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatCode(() -> template(other, "compra do mês", null)).doesNotThrowAnyException();
    }

    @Test
    void memberRemovalSetsCreatedByToNull() {
        UUID member = workspaces.addMember(ws, users.create("Caio Teste", "caio@example.com"), Role.ADULT);
        UUID tpl = template(ws, "Hortifruti", member);

        jdbc.sql("delete from memberships where id = :id").param("id", member).update();

        assertThat(count("shopping_list_templates", ws)).isEqualTo(1);
        assertThat(jdbc.sql("select created_by from shopping_list_templates where id = :id")
                        .param("id", tpl)
                        .query(UUID.class)
                        .optional())
                .isEmpty();
    }

    @Test
    void workspaceDeletionCascadesTemplatesAndItems() {
        UUID tpl = template(ws, "Compra semanal", null);
        UUID milk = product(ws, "Leite Exemplo 1 L");
        item(ws, tpl, milk, "2", 0);

        jdbc.sql("delete from workspaces where id = :id").param("id", ws).update();

        assertThat(count("shopping_list_templates", ws)).isZero();
        assertThat(count("shopping_list_template_items", ws)).isZero();
    }

    @Test
    void checksHoldNameAndQuantityLimits() {
        assertThatThrownBy(() -> template(ws, "   ", null)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> template(ws, "a".repeat(61), null))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatCode(() -> template(ws, "a".repeat(60), null)).doesNotThrowAnyException();

        UUID tpl = template(ws, "Cesta básica", null);
        UUID rice = product(ws, "Arroz Exemplo 5 kg");
        assertThatThrownBy(() -> item(ws, tpl, rice, "0", 0)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> item(ws, tpl, rice, "-1", 0)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatCode(() -> item(ws, tpl, rice, "0.5", 0)).doesNotThrowAnyException();
        assertThatThrownBy(() -> item(ws, tpl, rice, "1", 1)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void priceRecordsWorkspaceDateIndexExists() {
        assertThat(jdbc.sql("""
                        select exists (
                            select 1 from pg_indexes
                            where tablename = 'price_records'
                              and indexname = 'price_records_by_workspace_date')""")
                        .query(Boolean.class)
                        .single())
                .isTrue();
    }

    private long count(String table, UUID workspace) {
        return jdbc.sql("select count(*) from " + table + " where workspace_id = :ws")
                .param("ws", workspace)
                .query(Long.class)
                .single();
    }

    private UUID template(UUID workspace, String name, UUID createdBy) {
        return jdbc.sql("""
                        insert into shopping_list_templates (workspace_id, name, created_by)
                        values (:ws, :name, :by) returning id""")
                .param("ws", workspace)
                .param("name", name)
                .param("by", createdBy)
                .query(UUID.class)
                .single();
    }

    private UUID product(UUID workspace, String name) {
        return jdbc.sql("insert into products (workspace_id, name) values (:ws, :name) returning id")
                .param("ws", workspace)
                .param("name", name)
                .query(UUID.class)
                .single();
    }

    private void item(UUID workspace, UUID templateId, UUID productId, String quantity, int position) {
        jdbc.sql("""
                        insert into shopping_list_template_items (workspace_id, template_id, product_id, quantity, position)
                        values (:ws, :tpl, :p, cast(:q as numeric), :pos)""")
                .param("ws", workspace)
                .param("tpl", templateId)
                .param("p", productId)
                .param("q", quantity)
                .param("pos", position)
                .update();
    }
}
