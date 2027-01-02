package br.com.liberdadefamilia.learn;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.support.CsrfSession;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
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

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class LearnSimulationsIT {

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
    void setup() {
        ana = users.create("Ana Teste", "ana@example.com");
        ws = workspaces.createFor(ana);
        MvcTestResult result = mvc.put()
                .uri("/v1/workspaces/" + ws + "/modules/learn")
                .with(TestUsers.signedIn(ana, null))
                .with(CsrfSession.start(mvc, TestUsers.signedIn(ana, null)))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\":true}")
                .exchange();
        assertThat(result).hasStatusOk();
    }

    @Test
    void runsAllFourKindsAndStoresNothing() {
        long progressBefore = countProgress();
        long auditBefore = countAudit();

        MvcTestResult compound = simulate("compound", """
                        {"initialAmount":"1000.00","monthlyContribution":"200.00","annualRatePercent":"10.00",
                         "years":5,"annualInflationPercent":"4.00"}""");
        assertThat(compound).hasStatusOk();
        assertThat(JsonPath.<String>read(body(compound), "$.annualRealRatePercent"))
                .isEqualTo("5.77");
        assertThat(JsonPath.<Object>read(body(compound), "$.grossTotal")).isInstanceOf(String.class);

        MvcTestResult cash = simulate("cash-vs-installments", """
                        {"fullPrice":"1200.00","cashDiscountPercent":"0.00","installments":12,
                         "annualYieldPercent":"0.00","firstInstallmentToday":false}""");
        assertThat(cash).hasStatusOk();
        assertThat(JsonPath.<String>read(body(cash), "$.comparison")).isEqualTo("TIE");
        assertThat(JsonPath.<String>read(body(cash), "$.cashPrice")).isEqualTo("1200.00");

        MvcTestResult debt = simulate("debt-vs-save", """
                        {"debtBalance":"1000.00","monthlyDebtInterestPercent":"10.00",
                         "monthlyBudgetAvailable":"200.00","optionalExtraPayment":"100.00",
                         "referenceAnnualYieldPercent":"11.00"}""");
        assertThat(debt).hasStatusOk();
        assertThat(JsonPath.<String>read(body(debt), "$.equivalentAnnualDebtPercent"))
                .isEqualTo("213.84");

        MvcTestResult reserve = simulate("reserve-planner", """
                        {"monthlyEssentialCost":"3000.00","targetMonths":6,"currentReserve":"10000.00",
                         "monthlyDeposit":"500.00","annualRealReturnPercent":"5.00"}""");
        assertThat(reserve).hasStatusOk();
        assertThat(JsonPath.<String>read(body(reserve), "$.currentMonthsCovered"))
                .isEqualTo("3.3");
        assertThat(JsonPath.<String>read(body(reserve), "$.targetAmount")).isEqualTo("18000.00");

        assertThat(countProgress()).isEqualTo(progressBefore);
        assertThat(countAudit()).isEqualTo(auditBefore);

        MvcTestResult unknown = simulate("other", "{}");
        assertThat(unknown).hasStatus(404);
        assertThat(unknown).bodyJson().extractingPath("$.code").isEqualTo("learn.simulation-not-found");

        MvcTestResult badYears = simulate("compound", """
                        {"initialAmount":"1000.00","monthlyContribution":"0.00","annualRatePercent":"10.00",
                         "years":51,"annualInflationPercent":null}""");
        assertThat(badYears).hasStatus(422);
        assertThat(badYears).bodyJson().extractingPath("$.code").isEqualTo("learn.simulation-invalid");

        MvcTestResult badInstallments = simulate("cash-vs-installments", """
                        {"fullPrice":"1000.00","cashDiscountPercent":"0.00","installments":1,
                         "annualYieldPercent":"10.00","firstInstallmentToday":false}""");
        assertThat(badInstallments).hasStatus(422);
        assertThat(badInstallments).bodyJson().extractingPath("$.code").isEqualTo("learn.simulation-invalid");

        MvcTestResult badTarget = simulate("reserve-planner", """
                        {"monthlyEssentialCost":"3000.00","targetMonths":25,"currentReserve":"0.00",
                         "monthlyDeposit":"500.00","annualRealReturnPercent":null}""");
        assertThat(badTarget).hasStatus(422);
        assertThat(badTarget).bodyJson().extractingPath("$.code").isEqualTo("learn.simulation-invalid");

        MvcTestResult badDecimals = simulate("compound", """
                        {"initialAmount":"1000.123","monthlyContribution":"0.00","annualRatePercent":"10.00",
                         "years":5,"annualInflationPercent":null}""");
        assertThat(badDecimals).hasStatus(422);
        assertThat(badDecimals).bodyJson().extractingPath("$.code").isEqualTo("learn.simulation-invalid");
    }

    private MvcTestResult simulate(String kind, String jsonBody) {
        return mvc.post()
                .uri("/v1/workspaces/" + ws + "/learn/simulations/" + kind)
                .with(TestUsers.signedIn(ana, null))
                .with(CsrfSession.start(mvc, TestUsers.signedIn(ana, null)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonBody)
                .exchange();
    }

    private long countProgress() {
        return jdbc.sql("select count(*) from learning_lesson_progress where workspace_id = :ws")
                .param("ws", ws)
                .query(Long.class)
                .single();
    }

    private long countAudit() {
        return jdbc.sql("select count(*) from audit_events where workspace_id = :ws")
                .param("ws", ws)
                .query(Long.class)
                .single();
    }

    private static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
