package br.com.liberdadefamilia.builder.internal;

import static br.com.liberdadefamilia.workspace.Role.ADULT;
import static br.com.liberdadefamilia.workspace.Role.OWNER;
import static br.com.liberdadefamilia.workspace.Role.VIEWER;

import br.com.liberdadefamilia.builder.domain.EvaluationResult;
import br.com.liberdadefamilia.builder.internal.BuilderViews.BindingSourcesView;
import br.com.liberdadefamilia.builder.internal.BuilderViews.BoardDetailView;
import br.com.liberdadefamilia.builder.internal.BuilderViews.BoardsListView;
import br.com.liberdadefamilia.builder.internal.BuilderViews.BuilderTemplatesListView;
import br.com.liberdadefamilia.builder.internal.BuilderViews.CreateBoardRequest;
import br.com.liberdadefamilia.builder.internal.BuilderViews.EvaluateBoardRequest;
import br.com.liberdadefamilia.builder.internal.BuilderViews.UpdateBoardRequest;
import br.com.liberdadefamilia.workspace.ModuleKey;
import br.com.liberdadefamilia.workspace.RequiresModule;
import br.com.liberdadefamilia.workspace.WorkspaceMember;
import br.com.liberdadefamilia.workspace.WorkspaceScoped;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Construtor endpoints (§5.6). Every route requires {@link ModuleKey#BUILDER} and blocks {@code YOUTH} (403);
 * {@code VIEWER} reads and runs ephemeral evaluations, while {@code OWNER} and {@code ADULT} manage boards.
 */
@RestController
class BuilderController {

    private final BuilderBoardService service;

    BuilderController(BuilderBoardService service) {
        this.service = service;
    }

    @GetMapping("/v1/workspaces/{ws}/builder/boards")
    @WorkspaceScoped(allow = {OWNER, ADULT, VIEWER})
    @RequiresModule(ModuleKey.BUILDER)
    BoardsListView listBoards(WorkspaceMember member) {
        return service.list(member);
    }

    @GetMapping("/v1/workspaces/{ws}/builder/templates")
    @WorkspaceScoped(allow = {OWNER, ADULT, VIEWER})
    @RequiresModule(ModuleKey.BUILDER)
    BuilderTemplatesListView listBuilderTemplates(WorkspaceMember member) {
        return service.templates();
    }

    @PostMapping("/v1/workspaces/{ws}/builder/boards")
    @ResponseStatus(HttpStatus.CREATED)
    @WorkspaceScoped(allow = {OWNER, ADULT})
    @RequiresModule(ModuleKey.BUILDER)
    BoardDetailView createBoard(@Valid @RequestBody CreateBoardRequest request, WorkspaceMember member) {
        return service.create(member, request);
    }

    @GetMapping("/v1/workspaces/{ws}/builder/boards/{id}")
    @WorkspaceScoped(allow = {OWNER, ADULT, VIEWER})
    @RequiresModule(ModuleKey.BUILDER)
    BoardDetailView getBoard(@PathVariable UUID id, WorkspaceMember member) {
        return service.get(member, id);
    }

    @PutMapping("/v1/workspaces/{ws}/builder/boards/{id}")
    @WorkspaceScoped(allow = {OWNER, ADULT})
    @RequiresModule(ModuleKey.BUILDER)
    BoardDetailView updateBoard(
            @PathVariable UUID id, @Valid @RequestBody UpdateBoardRequest request, WorkspaceMember member) {
        return service.update(member, id, request);
    }

    @PostMapping("/v1/workspaces/{ws}/builder/boards/{id}/duplicate")
    @ResponseStatus(HttpStatus.CREATED)
    @WorkspaceScoped(allow = {OWNER, ADULT})
    @RequiresModule(ModuleKey.BUILDER)
    BoardDetailView duplicateBoard(@PathVariable UUID id, WorkspaceMember member) {
        return service.duplicate(member, id);
    }

    @PostMapping("/v1/workspaces/{ws}/builder/boards/{id}/archive")
    @WorkspaceScoped(allow = {OWNER, ADULT})
    @RequiresModule(ModuleKey.BUILDER)
    BoardDetailView archiveBoard(@PathVariable UUID id, WorkspaceMember member) {
        return service.archive(member, id);
    }

    @PostMapping("/v1/workspaces/{ws}/builder/boards/{id}/unarchive")
    @WorkspaceScoped(allow = {OWNER, ADULT})
    @RequiresModule(ModuleKey.BUILDER)
    BoardDetailView unarchiveBoard(@PathVariable UUID id, WorkspaceMember member) {
        return service.unarchive(member, id);
    }

    @DeleteMapping("/v1/workspaces/{ws}/builder/boards/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @WorkspaceScoped(allow = {OWNER, ADULT})
    @RequiresModule(ModuleKey.BUILDER)
    void deleteBoard(@PathVariable UUID id, WorkspaceMember member) {
        service.delete(member, id);
    }

    @PostMapping("/v1/workspaces/{ws}/builder/evaluate")
    @WorkspaceScoped(allow = {OWNER, ADULT, VIEWER})
    @RequiresModule(ModuleKey.BUILDER)
    EvaluationResult evaluateBoard(@Valid @RequestBody EvaluateBoardRequest request, WorkspaceMember member) {
        return service.evaluate(request.definition());
    }

    @GetMapping("/v1/workspaces/{ws}/builder/bindings/sources")
    @WorkspaceScoped(allow = {OWNER, ADULT, VIEWER})
    @RequiresModule(ModuleKey.BUILDER)
    BindingSourcesView listBindingSources(WorkspaceMember member) {
        return service.listBindingSources(member);
    }

    @PostMapping("/v1/workspaces/{ws}/builder/boards/{id}/refresh-bindings")
    @WorkspaceScoped(allow = {OWNER, ADULT})
    @RequiresModule(ModuleKey.BUILDER)
    BoardDetailView refreshBoardBindings(@PathVariable UUID id, WorkspaceMember member) {
        return service.refreshBindings(member, id);
    }
}
