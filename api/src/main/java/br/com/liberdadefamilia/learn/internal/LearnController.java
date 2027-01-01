package br.com.liberdadefamilia.learn.internal;

import static br.com.liberdadefamilia.workspace.Role.ADULT;
import static br.com.liberdadefamilia.workspace.Role.OWNER;
import static br.com.liberdadefamilia.workspace.Role.VIEWER;
import static br.com.liberdadefamilia.workspace.Role.YOUTH;

import br.com.liberdadefamilia.learn.internal.LearnViews.CashVsInstallmentsRequest;
import br.com.liberdadefamilia.learn.internal.LearnViews.CashVsInstallmentsResponse;
import br.com.liberdadefamilia.learn.internal.LearnViews.CompoundRequest;
import br.com.liberdadefamilia.learn.internal.LearnViews.CompoundResponse;
import br.com.liberdadefamilia.learn.internal.LearnViews.DebtVsSaveRequest;
import br.com.liberdadefamilia.learn.internal.LearnViews.DebtVsSaveResponse;
import br.com.liberdadefamilia.learn.internal.LearnViews.LearnPrefillView;
import br.com.liberdadefamilia.learn.internal.LearnViews.LearnProgressView;
import br.com.liberdadefamilia.learn.internal.LearnViews.LessonProgressView;
import br.com.liberdadefamilia.learn.internal.LearnViews.ReservePlannerRequest;
import br.com.liberdadefamilia.learn.internal.LearnViews.ReservePlannerResponse;
import br.com.liberdadefamilia.workspace.ModuleKey;
import br.com.liberdadefamilia.workspace.RequiresModule;
import br.com.liberdadefamilia.workspace.WorkspaceMember;
import br.com.liberdadefamilia.workspace.WorkspaceScoped;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * Central "Aprender" endpoints: 100% free (no {@code @RequiresPlan}) and open to all four roles for their own
 * lesson progress, safe prefill snapshots, and ephemeral educational simulations.
 */
@RestController
class LearnController {

    private final LearnProgressService progress;
    private final LearnPrefillService prefill;
    private final LearnSimulationService simulations;

    LearnController(LearnProgressService progress, LearnPrefillService prefill, LearnSimulationService simulations) {
        this.progress = progress;
        this.prefill = prefill;
        this.simulations = simulations;
    }

    @GetMapping("/v1/workspaces/{ws}/learn/progress")
    @WorkspaceScoped(allow = {OWNER, ADULT, YOUTH, VIEWER})
    @RequiresModule(ModuleKey.LEARN)
    LearnProgressView getProgress(WorkspaceMember member) {
        return progress.progress(member);
    }

    @PutMapping("/v1/workspaces/{ws}/learn/tracks/{trackSlug}/lessons/{lessonSlug}")
    @WorkspaceScoped(allow = {OWNER, ADULT, YOUTH, VIEWER})
    @RequiresModule(ModuleKey.LEARN)
    LessonProgressView completeLesson(
            @PathVariable String trackSlug, @PathVariable String lessonSlug, WorkspaceMember member) {
        return progress.complete(member, trackSlug, lessonSlug);
    }

    @DeleteMapping("/v1/workspaces/{ws}/learn/tracks/{trackSlug}/lessons/{lessonSlug}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @WorkspaceScoped(allow = {OWNER, ADULT, YOUTH, VIEWER})
    @RequiresModule(ModuleKey.LEARN)
    void uncompleteLesson(@PathVariable String trackSlug, @PathVariable String lessonSlug, WorkspaceMember member) {
        progress.uncomplete(member, trackSlug, lessonSlug);
    }

    @GetMapping("/v1/workspaces/{ws}/learn/prefill")
    @WorkspaceScoped(allow = {OWNER, ADULT, YOUTH, VIEWER})
    @RequiresModule(ModuleKey.LEARN)
    LearnPrefillView getPrefill(WorkspaceMember member) {
        return prefill.prefill(member);
    }

    @PostMapping("/v1/workspaces/{ws}/learn/simulations/{kind}")
    @WorkspaceScoped(allow = {OWNER, ADULT, YOUTH, VIEWER})
    @RequiresModule(ModuleKey.LEARN)
    @ApiResponse(
            responseCode = "200",
            content =
                    @Content(
                            schema =
                                    @Schema(
                                            oneOf = {
                                                CompoundResponse.class,
                                                CashVsInstallmentsResponse.class,
                                                DebtVsSaveResponse.class,
                                                ReservePlannerResponse.class
                                            })))
    Object simulateLearn(
            @Parameter(
                            schema =
                                    @Schema(
                                            allowableValues = {
                                                "compound",
                                                "cash-vs-installments",
                                                "debt-vs-save",
                                                "reserve-planner"
                                            }))
                    @PathVariable
                    String kind,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                            content =
                                    @Content(
                                            schema =
                                                    @Schema(
                                                            oneOf = {
                                                                CompoundRequest.class,
                                                                CashVsInstallmentsRequest.class,
                                                                DebtVsSaveRequest.class,
                                                                ReservePlannerRequest.class
                                                            })))
                    @RequestBody
                    JsonNode body) {
        return simulations.simulate(kind, body);
    }
}
