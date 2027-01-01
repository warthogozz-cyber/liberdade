package br.com.liberdadefamilia.ledger;

import static br.com.liberdadefamilia.workspace.Role.YOUTH;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.support.CsrfSession;
import br.com.liberdadefamilia.support.TestIds;
import br.com.liberdadefamilia.support.TestLedger;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;

/**
 * Product sales on transactions: validated on create (same venture & family, income only, quantity 1..100000, both
 * fields together, never YOUTH), idempotency checks sale fields, edits preserve them, and switching kind or venture is
 * refused with 422.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class TransactionSaleIT {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String PRODUCT_INVALID =
            "Esse produto não existe mais neste projeto. Escolha outro produto e envie de novo.";
    private static final String COMBINATION_INVALID =
            "Informe o produto e a quantidade (de 1 a 100.000) em uma receita do projeto.";
    private static final String SALE_KIND_INVALID =
            "Esta venda está ligada a um produto. Para mudar o tipo, apague e lance de novo.";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestUsers users;

    @Autowired
    TestWorkspaces workspaces;

    @Autowired
    TestLedger ledger;

    private UUID ana;
    private UUID leo;
    private UUID ws;
    private UUID wallet;
    private UUID leoWallet;
    private UUID corrente;
    private UUID mercado;
    private UUID salario;
    private UUID venture;
    private UUID product;
    private UUID otherProduct;

    @BeforeEach
    void family() {
        ana = users.create("Ana Teste", "ana@example.com");
        leo = users.create("Leo Teste", "leo@example.com");
        ws = workspaces.createFor(ana);
        UUID leoMembership = workspaces.addMember(ws, leo, YOUTH, "Leo");
        wallet = ledger.walletOf(ws);
        leoWallet = account("Carteira de Leo", leoMembership);
        corrente = account("Corrente", null);
        mercado = ledger.categoryOf(ws, "EXPENSE", "Mercado");
        salario = ledger.categoryOf(ws, "INCOME", "Salário");
        venture = venture(ws, "ACTIVE");
        product = product(ws, venture, "Chocotone 250 g");
        otherProduct = product(ws, venture, "Panetone 250 g");
    }

    @Test
    void createSaleIncomeWithProductAndQuantity() {
        UUID id = TestIds.v7();

        var created = post(ana, sale(id, wallet, venture, product, 3));

        assertThat(created).hasStatus(201);
        assertThat(created).bodyJson().extractingPath("$.ventureId").isEqualTo(venture.toString());
        assertThat(created).bodyJson().extractingPath("$.ventureProductId").isEqualTo(product.toString());
        assertThat(created).bodyJson().extractingPath("$.quantity").isEqualTo(3);

        var fetched = get(ana, "/transactions/" + id);
        assertThat(fetched).hasStatusOk();
        assertThat(fetched).bodyJson().extractingPath("$.ventureProductId").isEqualTo(product.toString());
        assertThat(fetched).bodyJson().extractingPath("$.quantity").isEqualTo(3);

        // Youth sees neither ventureId, ventureProductId nor quantity on a row in their account.
        UUID leoSale = TestIds.v7();
        assertThat(post(ana, sale(leoSale, leoWallet, venture, product, 2))).hasStatus(201);
        var youthView = get(leo, "/transactions/" + leoSale);
        assertThat(youthView).hasStatusOk();
        assertThat(youthView).bodyJson().extractingPath("$.ventureId").isNull();
        assertThat(youthView).bodyJson().extractingPath("$.ventureProductId").isNull();
        assertThat(youthView).bodyJson().extractingPath("$.quantity").isNull();
    }

    @Test
    void crossVentureAndForeignProductAreRefused() {
        UUID ventureB = venture(ws, "ACTIVE");
        UUID productB = product(ws, ventureB, "Bolo de pote");

        UUID id1 = TestIds.v7();
        var crossVenture = post(ana, sale(id1, wallet, venture, productB, 2));
        assertThat(crossVenture).hasStatus(422);
        assertThat(crossVenture).bodyJson().extractingPath("$.code").isEqualTo("transaction.venture-product-invalid");
        assertThat(crossVenture).bodyJson().extractingPath("$.detail").isEqualTo(PRODUCT_INVALID);
        assertThat(count("select count(*) from transactions where id = :id", id1))
                .isZero();

        UUID bia = users.create("Bia Teste", "bia@example.com");
        UUID otherWs = workspaces.createFor(bia);
        UUID foreignVenture = venture(otherWs, "ACTIVE");
        UUID foreignProduct = product(otherWs, foreignVenture, "Torta");

        UUID id2 = TestIds.v7();
        var foreign = post(ana, sale(id2, wallet, venture, foreignProduct, 2));
        assertThat(foreign).hasStatus(422);
        assertThat(foreign).bodyJson().extractingPath("$.code").isEqualTo("transaction.venture-product-invalid");
        assertThat(foreign).bodyJson().extractingPath("$.detail").isEqualTo(PRODUCT_INVALID);
        assertThat(count("select count(*) from transactions where id = :id", id2))
                .isZero();
    }

    @Test
    void invalidSaleCombinationsAreRefused() {
        // Only ventureProductId
        var onlyProduct = post(ana, sale(TestIds.v7(), wallet, venture, product, null));
        assertCombinationRejected(onlyProduct);

        // Only quantity
        var onlyQty = post(ana, sale(TestIds.v7(), wallet, venture, null, 3));
        assertCombinationRejected(onlyQty);

        // quantity = 0
        assertCombinationRejected(post(ana, sale(TestIds.v7(), wallet, venture, product, 0)));

        // quantity = 100_001
        assertCombinationRejected(post(ana, sale(TestIds.v7(), wallet, venture, product, 100_001)));

        // product without ventureId
        assertCombinationRejected(post(ana, sale(TestIds.v7(), wallet, null, product, 2)));

        // EXPENSE with sale
        Map<String, Object> expense = base(TestIds.v7(), "EXPENSE", wallet, mercado);
        expense.put("ventureId", venture.toString());
        expense.put("ventureProductId", product.toString());
        expense.put("quantity", 2);
        assertCombinationRejected(post(ana, expense));

        // TRANSFER with sale
        Map<String, Object> transfer = base(TestIds.v7(), "TRANSFER", wallet, null);
        transfer.put("toAccountId", corrente.toString());
        transfer.put("ventureId", venture.toString());
        transfer.put("ventureProductId", product.toString());
        transfer.put("quantity", 2);
        assertCombinationRejected(post(ana, transfer));

        // YOUTH sending sale
        assertThat(post(leo, sale(TestIds.v7(), leoWallet, venture, product, 1)))
                .hasStatus(422);
    }

    @Test
    void resendIsIdempotentAndConflictChecksSaleFields() {
        UUID id = TestIds.v7();
        Map<String, Object> payload = sale(id, wallet, venture, product, 3);
        assertThat(post(ana, payload)).hasStatus(201);

        var resend = post(ana, payload);
        assertThat(resend).hasStatusOk();
        assertThat(resend).bodyJson().extractingPath("$.ventureProductId").isEqualTo(product.toString());
        assertThat(resend).bodyJson().extractingPath("$.quantity").isEqualTo(3);
        assertThat(count("select count(*) from transactions where id = :id", id))
                .isEqualTo(1);

        var diffQty = post(ana, sale(id, wallet, venture, product, 4));
        assertThat(diffQty).hasStatus(409);

        var diffProduct = post(ana, sale(id, wallet, venture, otherProduct, 3));
        assertThat(diffProduct).hasStatus(409);
    }

    @Test
    void editPreservesSaleFields() {
        UUID id = TestIds.v7();
        assertThat(post(ana, sale(id, wallet, venture, product, 3))).hasStatus(201);

        Map<String, Object> body = edit(0, "INCOME", "120.00", salario);
        body.put("description", "Venda na feira");
        var edited = patch(ana, id, body);

        assertThat(edited).hasStatusOk();
        assertThat(edited).bodyJson().extractingPath("$.amount.amount").isEqualTo("120.00");
        assertThat(edited).bodyJson().extractingPath("$.description").isEqualTo("Venda na feira");
        assertThat(edited).bodyJson().extractingPath("$.ventureId").isEqualTo(venture.toString());
        assertThat(edited).bodyJson().extractingPath("$.ventureProductId").isEqualTo(product.toString());
        assertThat(edited).bodyJson().extractingPath("$.quantity").isEqualTo(3);
    }

    @Test
    void switchingSaleToExpenseOrTransferIsRefused() {
        UUID id = TestIds.v7();
        assertThat(post(ana, sale(id, wallet, venture, product, 3))).hasStatus(201);

        // EXPENSE
        var toExpense = patch(ana, id, edit(0, "EXPENSE", "99.00", mercado));
        assertSaleKindRejected(toExpense);

        // TRANSFER
        Map<String, Object> toTransferBody = edit(0, "TRANSFER", "99.00", null);
        toTransferBody.put("toAccountId", corrente.toString());
        assertSaleKindRejected(patch(ana, id, toTransferBody));

        // clearVenture = true
        Map<String, Object> clearBody = edit(0, "INCOME", "99.00", salario);
        clearBody.put("clearVenture", true);
        assertSaleKindRejected(patch(ana, id, clearBody));

        // different ventureId
        UUID otherVenture = venture(ws, "ACTIVE");
        Map<String, Object> switchVenture = edit(0, "INCOME", "99.00", salario);
        switchVenture.put("ventureId", otherVenture.toString());
        assertSaleKindRejected(patch(ana, id, switchVenture));

        var intact = get(ana, "/transactions/" + id);
        assertThat(intact).hasStatusOk();
        assertThat(intact).bodyJson().extractingPath("$.kind").isEqualTo("INCOME");
        assertThat(intact).bodyJson().extractingPath("$.ventureId").isEqualTo(venture.toString());
        assertThat(intact).bodyJson().extractingPath("$.ventureProductId").isEqualTo(product.toString());
        assertThat(intact).bodyJson().extractingPath("$.quantity").isEqualTo(3);
    }

    @Test
    void deletedProductKeepsQuantityInApi() {
        UUID id = TestIds.v7();
        assertThat(post(ana, sale(id, wallet, venture, product, 3))).hasStatus(201);

        jdbc.sql("delete from venture_products where id = :p")
                .param("p", product)
                .update();

        var after = get(ana, "/transactions/" + id);
        assertThat(after).hasStatusOk();
        assertThat(after).bodyJson().extractingPath("$.ventureId").isEqualTo(venture.toString());
        assertThat(after).bodyJson().extractingPath("$.ventureProductId").isNull();
        assertThat(after).bodyJson().extractingPath("$.quantity").isEqualTo(3);
    }

    private void assertCombinationRejected(MvcTestResult result) {
        assertThat(result).hasStatus(422);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("transaction.venture-product-invalid");
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo(COMBINATION_INVALID);
    }

    private void assertSaleKindRejected(MvcTestResult result) {
        assertThat(result).hasStatus(422);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("transaction.sale-kind-invalid");
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo(SALE_KIND_INVALID);
    }

    private UUID account(String name, @Nullable UUID owner) {
        return jdbc.sql("""
                        insert into accounts (workspace_id, name, type, currency, owner_membership_id)
                        values (:ws, :name, 'CHECKING', 'BRL', :owner)
                        returning id""")
                .param("ws", ws)
                .param("name", name)
                .param("owner", owner)
                .query(UUID.class)
                .single();
    }

    private UUID venture(UUID workspace, String status) {
        return jdbc.sql("""
                        insert into ventures (workspace_id, name, type, status, started_on, currency)
                        values (:ws, 'Doces', 'FOOD', :status, date '2026-10-01', 'BRL')
                        returning id""")
                .param("ws", workspace)
                .param("status", status)
                .query(UUID.class)
                .single();
    }

    private UUID product(UUID workspace, UUID ventureId, String name) {
        return jdbc.sql("""
                        insert into venture_products
                            (workspace_id, venture_id, name, unit_variable_cost, unit_price, planned_units_month,
                             currency, position)
                        values (:ws, :v, :name, 11.58, 33.00, 100, 'BRL', 0)
                        returning id""")
                .param("ws", workspace)
                .param("v", ventureId)
                .param("name", name)
                .query(UUID.class)
                .single();
    }

    private long count(String sql, UUID id) {
        return jdbc.sql(sql).param("id", id).query(Long.class).single();
    }

    private Map<String, Object> base(UUID id, String kind, UUID account, @Nullable UUID category) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", id.toString());
        body.put("kind", kind);
        body.put("amount", Map.of("amount", "99.00", "currency", "BRL"));
        body.put("occurredOn", "2026-11-05");
        body.put("accountId", account.toString());
        if (category != null) {
            body.put("categoryId", category.toString());
        }
        return body;
    }

    private Map<String, Object> sale(
            UUID id, UUID account, @Nullable UUID ventureId, @Nullable UUID productId, @Nullable Integer qty) {
        Map<String, Object> body = base(id, "INCOME", account, salario);
        if (ventureId != null) {
            body.put("ventureId", ventureId.toString());
        }
        if (productId != null) {
            body.put("ventureProductId", productId.toString());
        }
        if (qty != null) {
            body.put("quantity", qty);
        }
        return body;
    }

    private Map<String, Object> edit(long version, String kind, String amount, @Nullable UUID category) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("version", version);
        body.put("kind", kind);
        body.put("amount", Map.of("amount", amount, "currency", "BRL"));
        body.put("occurredOn", "2026-11-05");
        body.put("accountId", wallet.toString());
        if (category != null) {
            body.put("categoryId", category.toString());
        }
        return body;
    }

    private MvcTestResult post(UUID caller, Map<String, Object> body) {
        return mvc.post()
                .uri("/v1/workspaces/" + ws + "/transactions")
                .with(TestUsers.signedIn(caller, null))
                .with(CsrfSession.start(mvc, TestUsers.signedIn(caller, null)))
                .header("Idempotency-Key", (String) body.get("id"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(body))
                .exchange();
    }

    private MvcTestResult patch(UUID caller, UUID id, Map<String, Object> body) {
        return mvc.patch()
                .uri("/v1/workspaces/" + ws + "/transactions/" + id)
                .with(TestUsers.signedIn(caller, null))
                .with(CsrfSession.start(mvc, TestUsers.signedIn(caller, null)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(body))
                .exchange();
    }

    private MvcTestResult get(UUID caller, String path) {
        return mvc.get()
                .uri("/v1/workspaces/" + ws + path)
                .with(TestUsers.signedIn(caller, null))
                .exchange();
    }
}
