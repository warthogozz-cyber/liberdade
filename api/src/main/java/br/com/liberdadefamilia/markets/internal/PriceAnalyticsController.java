package br.com.liberdadefamilia.markets.internal;

import static br.com.liberdadefamilia.workspace.Role.ADULT;
import static br.com.liberdadefamilia.workspace.Role.OWNER;
import static br.com.liberdadefamilia.workspace.Role.VIEWER;
import static br.com.liberdadefamilia.workspace.Role.YOUTH;

import br.com.liberdadefamilia.billing.PlanKey;
import br.com.liberdadefamilia.billing.RequiresPlan;
import br.com.liberdadefamilia.markets.internal.MarketViews.BasketInflationView;
import br.com.liberdadefamilia.markets.internal.MarketViews.ProductHistoryView;
import br.com.liberdadefamilia.workspace.ModuleKey;
import br.com.liberdadefamilia.workspace.RequiresModule;
import br.com.liberdadefamilia.workspace.WorkspaceMember;
import br.com.liberdadefamilia.workspace.WorkspaceScoped;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Read-only price history and personal basket inflation endpoints. Open to every family role. */
@RestController
class PriceAnalyticsController {

    private final ProductHistoryService history;
    private final BasketInflationService inflation;

    PriceAnalyticsController(ProductHistoryService history, BasketInflationService inflation) {
        this.history = history;
        this.inflation = inflation;
    }

    /** Chronological price history for one product inside {@code 90d} or {@code 12m}. */
    @GetMapping("/v1/workspaces/{ws}/markets/products/{id}/history")
    @RequiresModule(ModuleKey.MARKETS)
    @WorkspaceScoped(allow = {OWNER, ADULT, YOUTH, VIEWER})
    @RequiresPlan(value = PlanKey.FAMILY, openWhileBillingOff = true)
    ProductHistoryView productHistory(
            @PathVariable UUID id, @RequestParam(defaultValue = "12m") String window, WorkspaceMember member) {
        return history.history(member.workspaceId(), id, window);
    }

    /** Family basket variation over {@code 12m} alongside the latest {@code IPCA_12M} when available. */
    @GetMapping("/v1/workspaces/{ws}/markets/inflation")
    @RequiresModule(ModuleKey.MARKETS)
    @WorkspaceScoped(allow = {OWNER, ADULT, YOUTH, VIEWER})
    @RequiresPlan(value = PlanKey.FAMILY, openWhileBillingOff = true)
    BasketInflationView inflation(@RequestParam(defaultValue = "12m") String window, WorkspaceMember member) {
        return inflation.inflation(member.workspaceId(), window);
    }
}
