package br.com.liberdadefamilia.privacy;

import static br.com.liberdadefamilia.workspace.Role.ADULT;
import static br.com.liberdadefamilia.workspace.Role.YOUTH;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.support.CsrfSession;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayInputStream;
import java.io.IOException;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** LGPD export v17: family archive includes builderBoards and construtor-quadros.csv; personal omits YOUTH (D9). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class BuilderExportIT {

    private static final byte[] UTF8_BOM = new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestUsers users;

    @Autowired
    TestWorkspaces workspaces;

    private UUID owner;
    private UUID adult;
    private UUID youth;
    private UUID ws;

    @BeforeEach
    void setup() {
        owner = users.create("Ana Teste", "ana" + UUID.randomUUID() + "@example.com");
        adult = users.create("Bia Teste", "bia" + UUID.randomUUID() + "@example.com");
        youth = users.create("Leo Teste", "leo" + UUID.randomUUID() + "@example.com");
        ws = workspaces.createFor(owner);
        workspaces.addMember(ws, adult, ADULT);
        workspaces.addMember(ws, youth, YOUTH);
        setBuilderModule(true);
    }

    @Test
    void familyExportIncludesBuilderBoardsAndCsvEvenWhenModuleOff() throws Exception {
        MvcTestResult created = postBoard(owner, "{\"templateSlug\":\"rateio-despesas-casa\"}");
        assertThat(created).hasStatus(201);
        UUID boardId = UUID.fromString(JsonPath.read(
                new String(created.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8), "$.id"));
        assertThat(mvc.post()
                        .uri("/v1/workspaces/" + ws + "/builder/boards/" + boardId + "/archive")
                        .with(TestUsers.signedIn(owner, null))
                        .with(CsrfSession.start(mvc, TestUsers.signedIn(owner, null)))
                        .exchange())
                .hasStatusOk();

        // Turn module OFF: LGPD export must still include the board
        setBuilderModule(false);

        MvcTestResult export = mvc.post()
                .uri("/v1/workspaces/" + ws + "/export")
                .with(TestUsers.signedIn(owner, null))
                .with(CsrfSession.start(mvc, TestUsers.signedIn(owner, null)))
                .exchange();
        assertThat(export).hasStatusOk();

        Map<String, byte[]> files = unzip(export.getResponse().getContentAsByteArray());
        String dados = new String(files.get("dados.json"), StandardCharsets.UTF_8);
        assertThat(JsonPath.<Integer>read(dados, "$.formatVersion")).isEqualTo(17);
        assertThat(JsonPath.<Boolean>read(dados, "$.modules.builder")).isFalse();
        assertThat(JsonPath.<List<Object>>read(dados, "$.builderBoards")).hasSize(1);
        assertThat(JsonPath.<String>read(dados, "$.builderBoards[0].title")).isEqualTo("Rateio de despesas da casa");

        byte[] csvBytes = files.get("construtor-quadros.csv");
        assertThat(csvBytes).startsWith(UTF8_BOM);
        String csv = new String(csvBytes, 3, csvBytes.length - 3, StandardCharsets.UTF_8);
        assertThat(csv)
                .startsWith("id;titulo;modelo;variaveis;tabelas;resumos;arquivado_em;criado_em;atualizado_em\r\n");
        assertThat(csv).contains("Rateio de despesas da casa;rateio-despesas-casa;3;1;4;");
    }

    @Test
    void exportNeutralizesFormulaPrefixedBoardTitleInCsv() throws Exception {
        assertThat(postBoard(owner, "{\"title\":\"=SOMA(1;2)\"}")).hasStatus(201);

        MvcTestResult export = mvc.post()
                .uri("/v1/workspaces/" + ws + "/export")
                .with(TestUsers.signedIn(owner, null))
                .with(CsrfSession.start(mvc, TestUsers.signedIn(owner, null)))
                .exchange();
        assertThat(export).hasStatusOk();

        Map<String, byte[]> files = unzip(export.getResponse().getContentAsByteArray());
        byte[] csvBytes = files.get("construtor-quadros.csv");
        String csv = new String(csvBytes, 3, csvBytes.length - 3, StandardCharsets.UTF_8);
        assertThat(csv).contains(";\"'=SOMA(1;2)\";");
    }

    @Test
    void youthPersonalExportOmitsBuilderBoards() throws Exception {
        assertThat(postBoard(adult, "{\"title\":\"Quadro da Bia\"}")).hasStatus(201);

        // Adult creator sees their own board in personal export
        MvcTestResult adultExport = mvc.post()
                .uri("/v1/me/export")
                .with(TestUsers.signedIn(adult, null))
                .with(CsrfSession.start(mvc, TestUsers.signedIn(adult, null)))
                .exchange();
        assertThat(adultExport).hasStatusOk();
        String adultJson = new String(
                unzip(adultExport.getResponse().getContentAsByteArray()).get("dados.json"), StandardCharsets.UTF_8);
        assertThat(JsonPath.<Integer>read(adultJson, "$.formatVersion")).isEqualTo(17);
        assertThat(JsonPath.<List<Object>>read(adultJson, "$.builderBoards")).hasSize(1);

        // Demoting Bia to YOUTH must omit builderBoards from personal export
        jdbc.sql("update memberships set role = 'YOUTH' where workspace_id = :ws and user_id = :user")
                .param("ws", ws)
                .param("user", adult)
                .update();
        MvcTestResult youthExport = mvc.post()
                .uri("/v1/me/export")
                .with(TestUsers.signedIn(adult, null))
                .with(CsrfSession.start(mvc, TestUsers.signedIn(adult, null)))
                .exchange();
        assertThat(youthExport).hasStatusOk();
        String youthJson = new String(
                unzip(youthExport.getResponse().getContentAsByteArray()).get("dados.json"), StandardCharsets.UTF_8);
        assertThat(JsonPath.<List<Object>>read(youthJson, "$.builderBoards")).isEmpty();
    }

    private void setBuilderModule(boolean enabled) {
        jdbc.sql("""
                        insert into workspace_modules (workspace_id, module_key, enabled)
                        values (:ws, 'builder', :enabled)
                        on conflict (workspace_id, module_key) do update set enabled = :enabled""").param("ws", ws).param("enabled", enabled).update();
    }

    private MvcTestResult postBoard(UUID caller, String body) {
        return mvc.post()
                .uri("/v1/workspaces/" + ws + "/builder/boards")
                .with(TestUsers.signedIn(caller, null))
                .with(CsrfSession.start(mvc, TestUsers.signedIn(caller, null)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    private static Map<String, byte[]> unzip(byte[] bytes) throws IOException {
        Map<String, byte[]> out = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                out.put(entry.getName(), in.readAllBytes());
            }
        }
        return out;
    }
}
