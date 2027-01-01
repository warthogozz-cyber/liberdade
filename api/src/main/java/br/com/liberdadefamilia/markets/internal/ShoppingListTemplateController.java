package br.com.liberdadefamilia.markets.internal;

import static br.com.liberdadefamilia.workspace.Role.ADULT;
import static br.com.liberdadefamilia.workspace.Role.OWNER;
import static br.com.liberdadefamilia.workspace.Role.VIEWER;
import static br.com.liberdadefamilia.workspace.Role.YOUTH;

import br.com.liberdadefamilia.billing.PlanKey;
import br.com.liberdadefamilia.billing.RequiresPlan;
import br.com.liberdadefamilia.markets.internal.MarketViews.ApplyTemplateView;
import br.com.liberdadefamilia.markets.internal.MarketViews.CreateTemplateRequest;
import br.com.liberdadefamilia.markets.internal.MarketViews.ListTemplateView;
import br.com.liberdadefamilia.markets.internal.MarketViews.ListTemplatesView;
import br.com.liberdadefamilia.markets.internal.MarketViews.UpdateTemplateRequest;
import br.com.liberdadefamilia.workspace.ModuleKey;
import br.com.liberdadefamilia.workspace.RequiresModule;
import br.com.liberdadefamilia.workspace.WorkspaceMember;
import br.com.liberdadefamilia.workspace.WorkspaceScoped;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Reusable shopping list templates. Everyone reads; Owner and Adult manage; Youth may apply to the active list. */
@RestController
class ShoppingListTemplateController {

    private final ShoppingListTemplateService templates;

    ShoppingListTemplateController(ShoppingListTemplateService templates) {
        this.templates = templates;
    }

    @GetMapping("/v1/workspaces/{ws}/markets/list/templates")
    @RequiresModule(ModuleKey.MARKETS)
    @WorkspaceScoped(allow = {OWNER, ADULT, YOUTH, VIEWER})
    @RequiresPlan(value = PlanKey.FAMILY, openWhileBillingOff = true)
    ListTemplatesView listTemplates(WorkspaceMember member) {
        return templates.listAll(member.workspaceId());
    }

    @PostMapping("/v1/workspaces/{ws}/markets/list/templates")
    @RequiresModule(ModuleKey.MARKETS)
    @WorkspaceScoped(allow = {OWNER, ADULT})
    @RequiresPlan(value = PlanKey.FAMILY, openWhileBillingOff = true)
    @ApiResponse(responseCode = "201", description = "Template created")
    ResponseEntity<ListTemplateView> createTemplate(
            @Valid @RequestBody CreateTemplateRequest request, WorkspaceMember member) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(templates.create(member.workspaceId(), member.membershipId(), request));
    }

    @PatchMapping("/v1/workspaces/{ws}/markets/list/templates/{id}")
    @RequiresModule(ModuleKey.MARKETS)
    @WorkspaceScoped(allow = {OWNER, ADULT})
    @RequiresPlan(value = PlanKey.FAMILY, openWhileBillingOff = true)
    ListTemplateView updateTemplate(
            @PathVariable UUID id, @Valid @RequestBody UpdateTemplateRequest request, WorkspaceMember member) {
        return templates.update(member.workspaceId(), id, request);
    }

    @DeleteMapping("/v1/workspaces/{ws}/markets/list/templates/{id}")
    @RequiresModule(ModuleKey.MARKETS)
    @WorkspaceScoped(allow = {OWNER, ADULT})
    @RequiresPlan(value = PlanKey.FAMILY, openWhileBillingOff = true)
    @ApiResponse(responseCode = "204", description = "Template deleted")
    ResponseEntity<Void> deleteTemplate(@PathVariable UUID id, WorkspaceMember member) {
        templates.delete(member.workspaceId(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/v1/workspaces/{ws}/markets/list/templates/{id}/apply")
    @RequiresModule(ModuleKey.MARKETS)
    @WorkspaceScoped(allow = {OWNER, ADULT, YOUTH})
    @RequiresPlan(value = PlanKey.FAMILY, openWhileBillingOff = true)
    ApplyTemplateView applyTemplate(@PathVariable UUID id, WorkspaceMember member) {
        return templates.apply(member.workspaceId(), member.membershipId(), id);
    }
}
