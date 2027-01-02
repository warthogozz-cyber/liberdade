package br.com.liberdadefamilia.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.support.CsrfSession;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class LearnExportIT {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    TestUsers users;

    @Autowired
    TestWorkspaces workspaces;

    @Test
    void personalExportIncludesLearningProgressEvenWhenModuleOff() {
        UUID ana = users.create("Ana Teste", "ana@example.com");
        UUID ws = workspaces.createFor(ana);
        toggleLearn(ana, ws, true);
        assertThat(complete(ana, ws, "organizar-o-mes", "olhar-entradas-e-saidas"))
                .hasStatusOk();
        toggleLearn(ana, ws, false);

        MvcTestResult result = exportMine(ana);
        assertThat(result).hasStatusOk();
        Map<String, byte[]> files = unzip(result);
        assertThat(files).containsKey("aprender-progresso.csv");

        String json = new String(files.get("dados.json"), StandardCharsets.UTF_8);
        assertThat(JsonPath.<Integer>read(json, "$.formatVersion")).isEqualTo(17);
        List<Map<String, Object>> progress = JsonPath.read(json, "$.learningProgress");
        assertThat(progress).hasSize(1);
        assertThat(progress.getFirst())
                .containsOnlyKeys("workspaceId", "trackSlug", "lessonSlug", "completedAt")
                .containsEntry("workspaceId", ws.toString())
                .containsEntry("trackSlug", "organizar-o-mes")
                .containsEntry("lessonSlug", "olhar-entradas-e-saidas");

        String csv = new String(files.get("aprender-progresso.csv"), StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\uFEFFfamilia;trilha;licao;concluida_em\r\n");
        assertThat(csv).contains(";organizar-o-mes;olhar-entradas-e-saidas;");
    }

    @Test
    void familyExportOmitsOtherMembersLearningProgress() {
        UUID ana = users.create("Ana Teste", "ana@example.com");
        UUID bia = users.create("Bia Teste", "bia@example.com");
        UUID ws = workspaces.createFor(ana);
        workspaces.addMember(ws, bia, Role.ADULT);
        toggleLearn(ana, ws, true);
        assertThat(complete(bia, ws, "organizar-o-mes", "olhar-entradas-e-saidas"))
                .hasStatusOk();

        MvcTestResult result = exportFamily(ana, ws);
        assertThat(result).hasStatusOk();
        Map<String, byte[]> files = unzip(result);
        assertThat(files).doesNotContainKey("aprender-progresso.csv");

        String json = new String(files.get("dados.json"), StandardCharsets.UTF_8);
        assertThat(JsonPath.<Integer>read(json, "$.formatVersion")).isEqualTo(17);
        assertThat(JsonPath.<Boolean>read(json, "$.modules.learn")).isTrue();
        Map<String, Object> root = JsonPath.read(json, "$");
        assertThat(root).doesNotContainKey("learningProgress");
    }

    private void toggleLearn(UUID caller, UUID ws, boolean enabled) {
        MvcTestResult result = mvc.put()
                .uri("/v1/workspaces/" + ws + "/modules/learn")
                .with(TestUsers.signedIn(caller, null))
                .with(CsrfSession.start(mvc, TestUsers.signedIn(caller, null)))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\":" + enabled + "}")
                .exchange();
        assertThat(result).hasStatusOk();
    }

    private MvcTestResult complete(UUID caller, UUID ws, String track, String lesson) {
        return mvc.put()
                .uri("/v1/workspaces/" + ws + "/learn/tracks/" + track + "/lessons/" + lesson)
                .with(TestUsers.signedIn(caller, null))
                .with(CsrfSession.start(mvc, TestUsers.signedIn(caller, null)))
                .exchange();
    }

    private MvcTestResult exportMine(UUID caller) {
        var session = TestUsers.signedIn(caller, null);
        return mvc.post()
                .uri("/v1/me/export")
                .with(session)
                .with(CsrfSession.start(mvc, session))
                .exchange();
    }

    private MvcTestResult exportFamily(UUID caller, UUID ws) {
        var session = TestUsers.signedIn(caller, null);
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
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                files.put(entry.getName(), zip.readAllBytes());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return files;
    }
}
