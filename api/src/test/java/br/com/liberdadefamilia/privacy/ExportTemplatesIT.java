package br.com.liberdadefamilia.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.support.CsrfSession;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Reusable shopping list templates and quick prices in the family's data export. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ExportTemplatesIT {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestUsers users;

    @Autowired
    TestWorkspaces workspaces;

    private UUID ana;
    private UUID ws;

    @BeforeEach
    void family() {
        ana = users.create("Ana Teste", "ana@example.com");
        ws = workspaces.createFor(ana);
    }

    @Test
    void emptyTemplateExportsOneRowWithBlankItemColumns() {
        UUID milk = product("Leite Exemplo 1 L");
        UUID coffee = product("Café Exemplo");
        UUID market = jdbc.sql("""
                        insert into markets (workspace_id, origin, name, kind)
                        values (:ws, 'FAMILY', 'Feira Livre Exemplo', 'MARKETPLACE')
                        returning id""").param("ws", ws).query(UUID.class).single();
        // Quick price without receipt_id
        jdbc.sql("""
                        insert into price_records
                            (workspace_id, market_id, product_id, receipt_id, observed_on, unit, quantity, unit_price)
                        values (:ws, :market, :product, null, date '2026-11-25', 'UN', 1.0, 5.50)""")
                .param("ws", ws)
                .param("market", market)
                .param("product", milk)
                .update();

        UUID filled = jdbc.sql("""
                        insert into shopping_list_templates (workspace_id, name, created_at, updated_at)
                        values (:ws, 'Compra do mês',
                                timestamptz '2026-11-20 12:00:00+00',
                                timestamptz '2026-11-21 12:00:00+00')
                        returning id""").param("ws", ws).query(UUID.class).single();
        jdbc.sql("""
                        insert into shopping_list_template_items (workspace_id, template_id, product_id, quantity, position)
                        values (:ws, :tpl, :milk, 2.5, 0),
                               (:ws, :tpl, :coffee, 1, 1)""")
                .param("ws", ws)
                .param("tpl", filled)
                .param("milk", milk)
                .param("coffee", coffee)
                .update();

        UUID empty = jdbc.sql("""
                        insert into shopping_list_templates (workspace_id, name, created_at, updated_at)
                        values (:ws, 'Vazio Exemplo',
                                timestamptz '2026-11-22 10:00:00+00',
                                timestamptz '2026-11-22 10:00:00+00')
                        returning id""").param("ws", ws).query(UUID.class).single();

        Map<String, byte[]> files = unzip(exportFamily());

        String csv = text(files.get("feira-modelos.csv"));
        assertThat(firstLine(files.get("feira-modelos.csv")))
                .endsWith("modelo_id;nome;criado_em;atualizado_em;produto_id;quantidade;posicao");
        assertThat(csv.lines().skip(1).toList())
                .containsExactly(
                        filled + ";Compra do mês;2026-11-20T12:00:00Z;2026-11-21T12:00:00Z;" + milk + ";2,5000;0",
                        filled + ";Compra do mês;2026-11-20T12:00:00Z;2026-11-21T12:00:00Z;" + coffee + ";1,0000;1",
                        empty + ";Vazio Exemplo;2026-11-22T10:00:00Z;2026-11-22T10:00:00Z;;;");

        String pricesCsv = text(files.get("feira-precos.csv"));
        assertThat(pricesCsv.lines().skip(1).toList())
                .containsExactly(milk + ";" + market + ";;2026-11-25;Unidade;1,0000;5,5000");

        String json = text(files.get("dados.json"));
        assertThat(JsonPath.<Integer>read(json, "$.formatVersion")).isEqualTo(16);
        assertThat(JsonPath.<List<String>>read(json, "$.shoppingListTemplates[*].name"))
                .containsExactly("Compra do mês", "Vazio Exemplo");
        assertThat(JsonPath.<List<?>>read(json, "$.shoppingListTemplates[1].items"))
                .isEmpty();
    }

    private UUID product(String name) {
        return jdbc.sql("insert into products (workspace_id, name) values (:ws, :name) returning id")
                .param("ws", ws)
                .param("name", name)
                .query(UUID.class)
                .single();
    }

    private MvcTestResult exportFamily() {
        var session = TestUsers.signedIn(ana, null);
        return mvc.post()
                .uri("/v1/workspaces/" + ws + "/export")
                .with(session)
                .with(CsrfSession.start(mvc, session))
                .exchange();
    }

    private static Map<String, byte[]> unzip(MvcTestResult result) {
        Map<String, byte[]> files = new LinkedHashMap<>();
        try (ZipInputStream zip =
                new ZipInputStream(new ByteArrayInputStream(result.getResponse().getContentAsByteArray()))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                files.put(entry.getName(), zip.readAllBytes());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return files;
    }

    private static String text(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static String firstLine(byte[] bytes) {
        return text(bytes).lines().findFirst().orElse("");
    }
}
