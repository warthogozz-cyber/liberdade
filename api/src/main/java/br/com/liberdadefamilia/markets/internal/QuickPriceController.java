package br.com.liberdadefamilia.markets.internal;

import static br.com.liberdadefamilia.workspace.Role.ADULT;
import static br.com.liberdadefamilia.workspace.Role.OWNER;

import br.com.liberdadefamilia.billing.PlanKey;
import br.com.liberdadefamilia.billing.RequiresPlan;
import br.com.liberdadefamilia.markets.internal.MarketViews.QuickPriceView;
import br.com.liberdadefamilia.markets.internal.MarketViews.RecordQuickPriceRequest;
import br.com.liberdadefamilia.workspace.ModuleKey;
import br.com.liberdadefamilia.workspace.RequiresModule;
import br.com.liberdadefamilia.workspace.WorkspaceMember;
import br.com.liberdadefamilia.workspace.WorkspaceScoped;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Records quick shelf or street-market prices without an NFC-e receipt. Owner and Adult only. */
@RestController
class QuickPriceController {

    private final QuickPriceService service;

    QuickPriceController(QuickPriceService service) {
        this.service = service;
    }

    @PostMapping("/v1/workspaces/{ws}/markets/prices")
    @RequiresModule(ModuleKey.MARKETS)
    @WorkspaceScoped(allow = {OWNER, ADULT})
    @RequiresPlan(value = PlanKey.FAMILY, openWhileBillingOff = true)
    ResponseEntity<QuickPriceView> recordQuickPrice(
            @Valid @RequestBody RecordQuickPriceRequest request, WorkspaceMember member) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.record(member, request));
    }
}
