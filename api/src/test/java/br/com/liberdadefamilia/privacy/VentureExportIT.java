package br.com.liberdadefamilia.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.support.CsrfSession;
import br.com.liberdadefamilia.support.TestIds;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import br.com.liberdadefamilia.workspace.Role;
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

/** The ventures in the data export: the family's zip has all of them, a person's zip only the ones they created. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class VentureExportIT {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestUsers users;

    @Autowired
    TestWorkspaces workspaces;

    private UUID ana;
    private UUID bia;
    private UUID ws;
    private UUID anaMember;
    private UUID biaMember;

    @BeforeEach
    void family() {
        ana = users.create("Ana Teste", "ana@example.com");
        bia = users.create("Bia Teste", "bia@example.com");
        ws = workspaces.createFor(ana);
        anaMember = workspaces.membershipOf(ws, ana);
        biaMember = workspaces.addMember(ws, bia, Role.ADULT, "Bibi");
    }

    @Test
    void familyExportHasVentures() {
        UUID doces = venture("Doces", "FOOD", "ACTIVE", "2026-10-01", null, "food-sweets", anaMember);
        item(doces, "FIXED_MONTHLY", "Gas", "270.00", 1);
        item(doces, "INITIAL", "Batedeira", "300.00", 0);
        item(doces, "INITIAL", "Panelas", "350.50", 1);
        product(doces, "Brigadeiro", "1.80", "5.00", 300, 0);
        step(doces, "Testar a receita", 0, true);
        step(doces, "Abrir o perfil", 1, false);
        UUID loja = venture("Loja", "RESALE", "CLOSED", "2026-01-10", "2026-06-30", null, biaMember);

        Map<String, byte[]> files = unzip(exportFamily(ana, ws));
        String json = text(files.get("dados.json"));

        assertThat(JsonPath.<Integer>read(json, "$.formatVersion")).isEqualTo(17);
        assertThat(JsonPath.<List<String>>read(json, "$.ventures[*].id"))
                .containsExactly(doces.toString(), loja.toString());
        assertThat(JsonPath.<String>read(json, "$.ventures[0].name")).isEqualTo("Doces");
        assertThat(JsonPath.<String>read(json, "$.ventures[0].status")).isEqualTo("ACTIVE");
        assertThat(JsonPath.<String>read(json, "$.ventures[0].periodKind")).isEqualTo("MONTHLY");
        assertThat(JsonPath.<String>read(json, "$.ventures[0].templateKey")).isEqualTo("food-sweets");
        assertThat(JsonPath.<String>read(json, "$.ventures[1].closedOn")).isEqualTo("2026-06-30");
        assertThat(JsonPath.<List<String>>read(json, "$.ventures[0].items[*].name"))
                .containsExactly("Batedeira", "Gas", "Panelas");
        assertThat(JsonPath.<String>read(json, "$.ventures[0].products[0].unitPrice.amount"))
                .isEqualTo("5.00");
        assertThat(JsonPath.<Integer>read(json, "$.ventures[0].products[0].plannedUnits"))
                .isEqualTo(300);
        assertThat(JsonPath.<List<String>>read(json, "$.ventures[0].steps[*].title"))
                .containsExactly("Testar a receita", "Abrir o perfil");
        assertThat(JsonPath.<Object>read(json, "$.ventures[0].steps[1].doneAt")).isNull();

        assertThat(firstLine(files.get("projetos.csv")))
                .endsWith("nome;tipo;situacao;inicio;encerramento;moeda;periodo;temporada_inicio;temporada_fim");
        assertThat(text(files.get("projetos.csv")))
                .contains("Doces;Culinária;Ativo;2026-10-01;;BRL;Mensal;;")
                .contains("Loja;Revenda;Encerrado;2026-01-10;2026-06-30;BRL;Mensal;;");
        assertThat(firstLine(files.get("projetos_itens.csv"))).endsWith("projeto;tipo;nome;valor;moeda");
        assertThat(text(files.get("projetos_itens.csv")))
                .contains("Doces;Fixo mensal;Gas;")
                .contains("350,50;BRL");
        assertThat(firstLine(files.get("projetos_produtos.csv")))
                .endsWith("projeto;nome;custo_unitario;preco;venda_prevista;moeda");
        assertThat(text(files.get("projetos_produtos.csv"))).contains("Brigadeiro;1,80;5,00;300;BRL");
        assertThat(firstLine(files.get("projetos_passos.csv"))).endsWith("projeto;posicao;passo;feito_em");
        assertThat(text(files.get("projetos_passos.csv")))
                .contains("Doces;1;Testar a receita;")
                .contains("Doces;2;Abrir o perfil;");
    }

    @Test
    void exportCarriesSeasonVenture() {
        UUID natal = venture("Natal", "FOOD", "PLANNING", null, null, "food-christmas", anaMember);
        jdbc.sql("""
                        update ventures
                        set period_kind = 'SEASON', season_starts_on = date '2026-11-01',
                            season_ends_on = date '2026-12-24'
                        where id = :v""").param("v", natal).update();
        item(natal, "FIXED_MONTHLY", "Divulgação", "60.00", 0);
        product(natal, "Chocotone 250 g", "11.58", "33.00", 100, 0);

        Map<String, byte[]> files = unzip(exportFamily(ana, ws));
        String json = text(files.get("dados.json"));

        assertThat(JsonPath.<Integer>read(json, "$.formatVersion")).isEqualTo(17);
        assertThat(JsonPath.<String>read(json, "$.ventures[0].periodKind")).isEqualTo("SEASON");
        assertThat(JsonPath.<String>read(json, "$.ventures[0].seasonStartsOn")).isEqualTo("2026-11-01");
        assertThat(JsonPath.<String>read(json, "$.ventures[0].seasonEndsOn")).isEqualTo("2026-12-24");
        assertThat(JsonPath.<Integer>read(json, "$.ventures[0].products[0].plannedUnits"))
                .isEqualTo(100);
        assertThat(text(files.get("projetos.csv")))
                .contains("Natal;Culinária;Planejando;;;BRL;Temporada;2026-11-01;2026-12-24");
        assertThat(text(files.get("projetos_itens.csv"))).contains("Natal;Fixo da temporada;Divulgação;60,00;BRL");
    }

    @Test
    void personExportHasOwnVentures() {
        venture("Doces", "FOOD", "PLANNING", null, null, null, anaMember);
        UUID biasVenture = venture("Bijuterias", "RESALE", "PLANNING", null, null, null, biaMember);
        item(biasVenture, "INITIAL", "Contas", "40.00", 0);

        String json = text(unzip(exportMine(bia)).get("dados.json"));

        assertThat(JsonPath.<Integer>read(json, "$.formatVersion")).isEqualTo(17);
        assertThat(JsonPath.<List<String>>read(json, "$.ventures[*].id")).containsExactly(biasVenture.toString());
        assertThat(JsonPath.<String>read(json, "$.ventures[0].familyName")).isNotEmpty();
        assertThat(JsonPath.<String>read(json, "$.ventures[0].items[0].name")).isEqualTo("Contas");
    }

    @Test
    void leaverKeepsVenturesWithNullCreator() {
        UUID biasVenture = venture("Bijuterias", "RESALE", "PLANNING", null, null, null, biaMember);

        jdbc.sql("delete from memberships where id = :id")
                .param("id", biaMember)
                .update();

        assertThat(jdbc.sql("select created_by is null from ventures where id = :id")
                        .param("id", biasVenture)
                        .query(Boolean.class)
                        .single())
                .isTrue();
        String json = text(unzip(exportFamily(ana, ws)).get("dados.json"));
        assertThat(JsonPath.<List<String>>read(json, "$.ventures[*].id")).containsExactly(biasVenture.toString());
    }

    @Test
    void transactionsCarryVenture() {
        UUID doces = venture("Doces", "FOOD", "ACTIVE", "2026-10-01", null, "food-sweets", anaMember);
        UUID chocotone = jdbc.sql("""
                        insert into venture_products (workspace_id, venture_id, name, unit_variable_cost, unit_price,
                                                      planned_units_month, currency, position)
                        values (:ws, :venture, 'Chocotone 250 g', 11.58, 33.00, 100, 'BRL', 0)
                        returning id""")
                .param("ws", ws)
                .param("venture", doces)
                .query(UUID.class)
                .single();
        UUID account = account("Conta da casa", null);
        UUID marked = transaction(account, "INCOME", "Venda de bolo", anaMember, doces);
        UUID sold = saleTransaction(account, "Venda chocotone", anaMember, doces, chocotone, 3);
        UUID plain = transaction(account, "EXPENSE", "Mercado", anaMember, null);

        Map<String, byte[]> familyFiles = unzip(exportFamily(ana, ws));
        String family = text(familyFiles.get("dados.json"));
        assertThat(JsonPath.<Integer>read(family, "$.formatVersion")).isEqualTo(17);
        assertThat(JsonPath.<List<String>>read(family, "$.transactions[?(@.id=='" + marked + "')].ventureId"))
                .containsExactly(doces.toString());
        assertThat(JsonPath.<List<Object>>read(family, "$.transactions[?(@.id=='" + marked + "')].ventureProductId"))
                .containsExactly((Object) null);
        assertThat(JsonPath.<List<Object>>read(family, "$.transactions[?(@.id=='" + marked + "')].quantity"))
                .containsExactly((Object) null);
        assertThat(JsonPath.<List<String>>read(family, "$.transactions[?(@.id=='" + sold + "')].ventureProductId"))
                .containsExactly(chocotone.toString());
        assertThat(JsonPath.<List<Integer>>read(family, "$.transactions[?(@.id=='" + sold + "')].quantity"))
                .containsExactly(3);
        assertThat(JsonPath.<List<Object>>read(family, "$.transactions[?(@.id=='" + plain + "')].ventureId"))
                .containsExactly((Object) null);

        assertThat(firstLine(familyFiles.get("lancamentos.csv"))).endsWith(";tags;projeto;produto_projeto;quantidade");
        assertThat(text(familyFiles.get("lancamentos.csv")))
                .containsPattern("Venda de bolo[^\n]*;Doces;;\r?\n")
                .containsPattern("Venda chocotone[^\n]*;Doces;Chocotone 250 g;3\r?\n")
                .containsPattern("Mercado[^\n]*;;;\r?\n");

        Map<String, byte[]> mine = unzip(exportMine(ana));
        assertThat(JsonPath.<List<String>>read(
                        text(mine.get("dados.json")), "$.transactions[?(@.id=='" + sold + "')].ventureProductId"))
                .containsExactly(chocotone.toString());
        assertThat(JsonPath.<List<Integer>>read(
                        text(mine.get("dados.json")), "$.transactions[?(@.id=='" + sold + "')].quantity"))
                .containsExactly(3);
        assertThat(firstLine(mine.get("lancamentos.csv"))).endsWith(";tags;projeto;produto_projeto;quantidade");
        assertThat(text(mine.get("lancamentos.csv")))
                .containsPattern("Venda chocotone[^\n]*;Doces;Chocotone 250 g;3\r?\n");
    }

    @Test
    void youthPersonExportHasNoVenture() {
        UUID davi = users.create("Davi Teste", "davi@example.com");
        UUID daviMember = workspaces.addMember(ws, davi, Role.YOUTH, "Davi");
        UUID doces = venture("Doces", "FOOD", "ACTIVE", "2026-10-01", null, "food-sweets", anaMember);
        UUID chocotone = jdbc.sql("""
                        insert into venture_products (workspace_id, venture_id, name, unit_variable_cost, unit_price,
                                                      planned_units_month, currency, position)
                        values (:ws, :venture, 'Chocotone 250 g', 11.58, 33.00, 100, 'BRL', 0)
                        returning id""")
                .param("ws", ws)
                .param("venture", doces)
                .query(UUID.class)
                .single();
        UUID account = account("Mesada", daviMember);
        saleTransaction(account, "Venda da mesada", daviMember, doces, chocotone, 3);

        Map<String, byte[]> files = unzip(exportMine(davi));

        String json = text(files.get("dados.json"));
        assertThat(JsonPath.<List<String>>read(json, "$.transactions[*].description"))
                .containsExactly("Venda da mesada");
        assertThat(json).doesNotContain(doces.toString());
        assertThat(json).doesNotContain(chocotone.toString());
        assertThat(JsonPath.<List<Object>>read(json, "$.transactions[*].ventureProductId"))
                .containsExactly((Object) null);
        assertThat(JsonPath.<List<Object>>read(json, "$.transactions[*].quantity"))
                .containsExactly((Object) null);
        assertThat(JsonPath.<List<Object>>read(json, "$.ventures")).isEmpty();
        assertThat(text(files.get("lancamentos.csv")))
                .doesNotContain("Doces")
                .doesNotContain("Chocotone 250 g")
                .containsPattern("Venda da mesada[^\n]*;;;\r?\n");
    }

    @Test
    void exportCarriesSuppliesAndRecipes() {
        UUID doces = venture("Doces", "FOOD", "ACTIVE", "2026-10-01", null, "food-sweets", anaMember);
        jdbc.sql("""
                        update ventures set hourly_rate = 15.00, card_fee_percent = 3.0, target_margin_percent = 50.0
                        where id = :v""").param("v", doces).update();
        UUID butter = jdbc.sql("""
                        insert into venture_supplies
                            (workspace_id, venture_id, name, kind, unit, package_quantity, package_price, position)
                        values (:ws, :v, 'Manteiga', 'INGREDIENT', 'G', 500, 29.90, 0) returning id""")
                .param("ws", ws)
                .param("v", doces)
                .query(UUID.class)
                .single();
        UUID tin = jdbc.sql("""
                        insert into venture_supplies
                            (workspace_id, venture_id, name, kind, unit, package_quantity, package_price, position)
                        values (:ws, :v, 'Forma', 'PACKAGING', 'UN', 25, 24.00, 1) returning id""")
                .param("ws", ws)
                .param("v", doces)
                .query(UUID.class)
                .single();
        UUID chocotone = jdbc.sql("""
                        insert into venture_products
                            (workspace_id, venture_id, name, unit_variable_cost, unit_price, planned_units_month,
                             currency, position, cost_mode, recipe_yield, loss_percent, labour_minutes)
                        values (:ws, :v, 'Chocotone', 11.4600, 29.90, 10, 'BRL', 0, 'RECIPE', 4, 5.0, 45)
                        returning id""")
                .param("ws", ws)
                .param("v", doces)
                .query(UUID.class)
                .single();
        jdbc.sql("""
                        insert into venture_recipe_lines
                            (workspace_id, venture_id, product_id, supply_id, quantity, per, position)
                        values (:ws, :v, :p, :s, 250, 'BATCH', 0),
                                (:ws, :v, :p, :t, 1, 'UNIT', 1)""")
                .param("ws", ws)
                .param("v", doces)
                .param("p", chocotone)
                .param("s", butter)
                .param("t", tin)
                .update();

        Map<String, byte[]> files = unzip(exportFamily(ana, ws));
        String json = text(files.get("dados.json"));

        assertThat(JsonPath.<Integer>read(json, "$.formatVersion")).isEqualTo(17);
        assertThat(JsonPath.<String>read(json, "$.ventures[0].hourlyRate.amount"))
                .isEqualTo("15.00");
        assertThat(JsonPath.<Number>read(json, "$.ventures[0].cardFeePercent").doubleValue())
                .isEqualTo(3.0);
        assertThat(JsonPath.<Number>read(json, "$.ventures[0].targetMarginPercent")
                        .doubleValue())
                .isEqualTo(50.0);
        assertThat(JsonPath.<List<String>>read(json, "$.ventures[0].supplies[*].name"))
                .containsExactly("Manteiga", "Forma");
        assertThat(JsonPath.<String>read(json, "$.ventures[0].products[0].costMode"))
                .isEqualTo("RECIPE");
        assertThat(JsonPath.<Integer>read(json, "$.ventures[0].products[0].recipeYield"))
                .isEqualTo(4);
        assertThat(JsonPath.<Integer>read(json, "$.ventures[0].products[0].labourMinutes"))
                .isEqualTo(45);
        assertThat(JsonPath.<List<String>>read(json, "$.ventures[0].products[0].recipeLines[*].supplyId"))
                .containsExactly(butter.toString(), tin.toString());

        assertThat(firstLine(files.get("projetos_insumos.csv")))
                .endsWith("projeto;nome;tipo;unidade;pacote;preco;moeda");
        assertThat(text(files.get("projetos_insumos.csv")))
                .contains("Doces;Manteiga;Ingrediente;Grama;500,000;29,90;BRL")
                .contains("Doces;Forma;Embalagem;Unidade;25,000;24,00;BRL");
        assertThat(firstLine(files.get("projetos_fichas.csv"))).endsWith("projeto;produto;insumo;quantidade;por");
        assertThat(text(files.get("projetos_fichas.csv")))
                .contains("Doces;Chocotone;Manteiga;250,000;por ficha")
                .contains("Doces;Chocotone;Forma;1,000;por unidade");
    }

    // --- seed ---

    private UUID account(String name, UUID owner) {
        return jdbc.sql("""
                        insert into accounts (workspace_id, name, type, currency, initial_balance, owner_membership_id)
                        values (:ws, :name, 'CHECKING', 'BRL', 0, :owner)
                        returning id""")
                .param("ws", ws)
                .param("name", name)
                .param("owner", owner)
                .query(UUID.class)
                .single();
    }

    private UUID transaction(UUID account, String kind, String description, UUID member, UUID venture) {
        UUID id = TestIds.v7();
        jdbc.sql("""
                        insert into transactions
                            (id, workspace_id, kind, amount, currency, occurred_on, account_id, category_id, description,
                             member_id, created_by, venture_id)
                        values (:id, :ws, :kind, 10, 'BRL', date '2026-11-10', :account,
                                (select id from categories where workspace_id = :ws and kind = :kind
                                 and parent_id is null order by name limit 1), :description, :member,
                                :member, :venture)""")
                .param("id", id)
                .param("ws", ws)
                .param("kind", kind)
                .param("account", account)
                .param("description", description)
                .param("member", member)
                .param("venture", venture)
                .update();
        return id;
    }

    private UUID saleTransaction(
            UUID account, String description, UUID member, UUID venture, UUID productId, int quantity) {
        UUID id = TestIds.v7();
        jdbc.sql("""
                        insert into transactions
                            (id, workspace_id, kind, amount, currency, occurred_on, account_id, category_id, description,
                             member_id, created_by, venture_id, venture_product_id, quantity)
                        values (:id, :ws, 'INCOME', 99, 'BRL', date '2026-11-10', :account,
                                (select id from categories where workspace_id = :ws and kind = 'INCOME'
                                 and parent_id is null order by name limit 1), :description, :member,
                                :member, :venture, :productId, :quantity)""")
                .param("id", id)
                .param("ws", ws)
                .param("account", account)
                .param("description", description)
                .param("member", member)
                .param("venture", venture)
                .param("productId", productId)
                .param("quantity", quantity)
                .update();
        return id;
    }

    private UUID venture(
            String name,
            String type,
            String status,
            String startedOn,
            String closedOn,
            String templateKey,
            UUID createdBy) {
        return jdbc.sql("""
                        insert into ventures (workspace_id, name, type, status, started_on, closed_on, currency,
                                              template_key, created_by)
                        values (:ws, :name, :type, :status, cast(:startedOn as date), cast(:closedOn as date), 'BRL',
                                :templateKey, :createdBy)
                        returning id""")
                .param("ws", ws)
                .param("name", name)
                .param("type", type)
                .param("status", status)
                .param("startedOn", startedOn)
                .param("closedOn", closedOn)
                .param("templateKey", templateKey)
                .param("createdBy", createdBy)
                .query(UUID.class)
                .single();
    }

    private void item(UUID venture, String kind, String name, String amount, int position) {
        jdbc.sql("""
                        insert into venture_cost_items (workspace_id, venture_id, kind, name, amount, currency, position)
                        values (:ws, :venture, :kind, :name, cast(:amount as numeric), 'BRL', :position)""")
                .param("ws", ws)
                .param("venture", venture)
                .param("kind", kind)
                .param("name", name)
                .param("amount", amount)
                .param("position", position)
                .update();
    }

    private void product(UUID venture, String name, String cost, String price, int units, int position) {
        jdbc.sql("""
                        insert into venture_products (workspace_id, venture_id, name, unit_variable_cost, unit_price,
                                                      planned_units_month, currency, position)
                        values (:ws, :venture, :name, cast(:cost as numeric), cast(:price as numeric), :units, 'BRL',
                                :position)""")
                .param("ws", ws)
                .param("venture", venture)
                .param("name", name)
                .param("cost", cost)
                .param("price", price)
                .param("units", units)
                .param("position", position)
                .update();
    }

    private void step(UUID venture, String title, int position, boolean done) {
        jdbc.sql("""
                        insert into venture_steps (workspace_id, venture_id, title, position, done_at)
                        values (:ws, :venture, :title, :position, case when :done then now() end)""")
                .param("ws", ws)
                .param("venture", venture)
                .param("title", title)
                .param("position", position)
                .param("done", done)
                .update();
    }

    // --- requests ---

    private MvcTestResult exportMine(UUID user) {
        return export("/v1/me/export", user);
    }

    private MvcTestResult exportFamily(UUID user, UUID workspace) {
        return export("/v1/workspaces/" + workspace + "/export", user);
    }

    private MvcTestResult export(String uri, UUID user) {
        var session = TestUsers.signedIn(user, null);
        return mvc.post()
                .uri(uri)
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
