package br.com.liberdadefamilia.ventures.internal;

import static br.com.liberdadefamilia.workspace.Role.ADULT;
import static br.com.liberdadefamilia.workspace.Role.OWNER;
import static br.com.liberdadefamilia.workspace.Role.VIEWER;

import br.com.liberdadefamilia.ledger.LedgerFigures;
import br.com.liberdadefamilia.ledger.TransactionKind;
import br.com.liberdadefamilia.ledger.VentureFlow;
import br.com.liberdadefamilia.ledger.VentureProductSale;
import br.com.liberdadefamilia.ventures.domain.ActualVsPlanned;
import br.com.liberdadefamilia.ventures.domain.ActualVsPlannedResult;
import br.com.liberdadefamilia.ventures.domain.PeriodKind;
import br.com.liberdadefamilia.ventures.domain.VentureFigures;
import br.com.liberdadefamilia.workspace.ModuleKey;
import br.com.liberdadefamilia.workspace.RequiresModule;
import br.com.liberdadefamilia.workspace.WorkspaceMember;
import br.com.liberdadefamilia.workspace.WorkspaceScoped;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** A project's real months against its plan. It reads only; everyone but the youth may see it. */
@RestController
class ActualVsPlannedController {

    private final VentureRepository ventures;
    private final VentureService service;
    private final LedgerFigures ledger;
    private final Clock clock;

    ActualVsPlannedController(VentureRepository ventures, VentureService service, LedgerFigures ledger, Clock clock) {
        this.ventures = ventures;
        this.service = service;
        this.ledger = ledger;
        this.clock = clock;
    }

    /**
     * The months, the totals, the product sales and the real payback of the project, the current month being the one
     * in the family's time zone. Season ventures cut off strictly at {@code seasonEndsOn} (or {@code closedOn}, if
     * earlier).
     *
     * @throws VentureNotFoundException when the family has no such project
     */
    @GetMapping("/v1/workspaces/{ws}/ventures/{id}/actual-vs-planned")
    @RequiresModule(ModuleKey.VENTURES)
    @WorkspaceScoped(allow = {OWNER, ADULT, VIEWER})
    ActualVsPlannedView getActualVsPlanned(@PathVariable UUID id, WorkspaceMember member) {
        UUID workspaceId = member.workspaceId();
        StoredVenture venture = ventures.find(workspaceId, id).orElseThrow(VentureNotFoundException::new);
        VentureFigures planned = service.figuresOf(venture);
        ActualVsPlannedResult result;
        List<VentureProductSale> sales;
        YearMonth cutoffMonth;
        if (venture.periodKind() == PeriodKind.SEASON
                && venture.seasonStartsOn() != null
                && venture.seasonEndsOn() != null) {
            LocalDate endDate = venture.closedOn() != null && venture.closedOn().isBefore(venture.seasonEndsOn())
                    ? venture.closedOn()
                    : venture.seasonEndsOn();
            cutoffMonth = YearMonth.from(endDate);
            sales = ledger.ventureProductSales(workspaceId, id, endDate);
            Integer paidBackUnit = paidBackUnit(ledger.ventureFlowsUntil(workspaceId, id, endDate));
            result = ActualVsPlanned.computeSeason(
                    planned,
                    venture.startedOn(),
                    venture.closedOn(),
                    venture.seasonStartsOn(),
                    venture.seasonEndsOn(),
                    venture.status(),
                    ledger.ventureMonthsUntil(workspaceId, id, endDate),
                    paidBackUnit);
        } else {
            YearMonth currentMonth = YearMonth.from(LocalDate.ofInstant(clock.instant(), member.timezone()));
            cutoffMonth = venture.closedOn() != null ? YearMonth.from(venture.closedOn()) : currentMonth;
            sales = ledger.ventureProductSales(workspaceId, id, null);
            result = ActualVsPlanned.compute(
                    planned,
                    venture.startedOn(),
                    venture.closedOn(),
                    venture.status(),
                    ledger.ventureMonths(workspaceId, id),
                    currentMonth);
        }
        return ActualVsPlannedView.of(
                venture.periodKind(),
                venture.seasonStartsOn(),
                venture.seasonEndsOn(),
                venture.products(),
                sales,
                result,
                planned,
                Currency.getInstance(venture.currency()),
                cutoffMonth);
    }

    /**
     * D5: walks confirmed flows chronologically; returns the cumulative sold units at the first moment the running
     * balance returns from negative to zero or above, or null when it never did or no product units were sold.
     */
    static @Nullable Integer paidBackUnit(List<VentureFlow> flows) {
        BigDecimal running = BigDecimal.ZERO;
        boolean wasNegative = false;
        int soldUnits = 0;
        for (VentureFlow flow : flows) {
            if (flow.kind() == TransactionKind.INCOME) {
                running = running.add(flow.amount());
                if (flow.quantity() != null) {
                    soldUnits += flow.quantity();
                }
            } else if (flow.kind() == TransactionKind.EXPENSE) {
                running = running.subtract(flow.amount());
            }
            if (running.signum() < 0) {
                wasNegative = true;
            } else if (wasNegative) {
                return soldUnits > 0 ? soldUnits : null;
            }
        }
        return null;
    }
}
