package br.com.liberdadefamilia.ventures.internal;

import br.com.liberdadefamilia.billing.PlanKey;
import br.com.liberdadefamilia.billing.Plans;
import br.com.liberdadefamilia.ledger.LedgerFigures;
import br.com.liberdadefamilia.shared.Money;
import br.com.liberdadefamilia.ventures.VentureActivated;
import br.com.liberdadefamilia.ventures.VentureChanged;
import br.com.liberdadefamilia.ventures.VentureClosed;
import br.com.liberdadefamilia.ventures.VentureDeleted;
import br.com.liberdadefamilia.ventures.domain.CostLine;
import br.com.liberdadefamilia.ventures.domain.PeriodKind;
import br.com.liberdadefamilia.ventures.domain.Pricing;
import br.com.liberdadefamilia.ventures.domain.ProductLine;
import br.com.liberdadefamilia.ventures.domain.RecipeCalculator;
import br.com.liberdadefamilia.ventures.domain.StatusTransition;
import br.com.liberdadefamilia.ventures.domain.VentureCalculator;
import br.com.liberdadefamilia.ventures.domain.VentureFigures;
import br.com.liberdadefamilia.ventures.domain.VentureStatus;
import br.com.liberdadefamilia.ventures.domain.VentureType;
import br.com.liberdadefamilia.workspace.Role;
import br.com.liberdadefamilia.workspace.WorkspaceMember;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The family's extra-income projects: create from a model or blank, edit, change status, delete, and the Grátis
 * limit (D5 to D7). Only closing and deleting are audited.
 */
@Service
class VentureService {

    /** The projects outside CLOSED a family on the Grátis plan may have while selling is on (D7). */
    static final int FREE_ACTIVE_VENTURES = 1;

    private static final String BRL = "BRL";

    private final VentureRepository ventures;
    private final LedgerFigures ledger;
    private final Plans plans;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    VentureService(
            VentureRepository ventures,
            LedgerFigures ledger,
            Plans plans,
            ApplicationEventPublisher events,
            Clock clock) {
        this.ventures = ventures;
        this.ledger = ledger;
        this.plans = plans;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    VenturesView list(WorkspaceMember member) {
        UUID workspaceId = member.workspaceId();
        List<VentureSummary> summaries =
                ventures.list(workspaceId).stream().map(VentureService::summary).toList();
        return new VenturesView(summaries, canManage(member) && limitReached(workspaceId));
    }

    @Transactional(readOnly = true)
    VentureView get(WorkspaceMember member, UUID id) {
        UUID workspaceId = member.workspaceId();
        return view(workspaceId, ventures.find(workspaceId, id).orElseThrow(VentureNotFoundException::new));
    }

    /** The tracks and models with the figures of each example, in reais. */
    TemplatesView templates() {
        Currency brl = Currency.getInstance(BRL);
        int year = LocalDate.now(clock).getYear();
        return new TemplatesView(TemplateCatalog.tracks().stream()
                .map(track -> new TemplatesView.TrackView(
                        track.key(),
                        track.name(),
                        track.description(),
                        track.educational(),
                        track.templates().stream()
                                .map(template -> templateView(template, brl, year))
                                .toList()))
                .toList());
    }

    /**
     * Creates the project in the family's base currency, from a model or blank. A family whose currency is not BRL
     * gets the model's type and steps but none of its values, which are in reais.
     *
     * @throws VentureRejectedException when the name, type or model is wrong
     * @throws VentureLimitReachedException when the Grátis limit stops it
     */
    @Transactional
    VentureView create(WorkspaceMember member, CreateVentureRequest request) {
        UUID workspaceId = member.workspaceId();
        VentureValidation.projectName(request.name());
        Template template = null;
        VentureType type = request.type();
        if (request.templateKey() != null) {
            template = TemplateCatalog.template(request.templateKey())
                    .orElseThrow(VentureRejectedException::templateUnknown);
            type = template.type();
        }
        if (type == null) {
            throw VentureRejectedException.invalid("Escolha o tipo do projeto.");
        }
        String currency = member.baseCurrency().getCurrencyCode();
        PeriodKind periodKind = request.periodKind() == null ? PeriodKind.MONTHLY : request.periodKind();
        LocalDate seasonStartsOn = request.seasonStartsOn();
        LocalDate seasonEndsOn = request.seasonEndsOn();
        BigDecimal hourlyRate = BigDecimal.ZERO;
        BigDecimal cardFeePercent = BigDecimal.ZERO;
        BigDecimal targetMarginPercent = VentureValidation.DEFAULT_TARGET_MARGIN_PERCENT;
        if (template == null) {
            VentureValidation.seasonDates(periodKind, seasonStartsOn, seasonEndsOn);
        } else {
            periodKind = template.periodKind();
            int year = today(member).getYear();
            seasonStartsOn = template.seasonStart() == null
                    ? null
                    : template.seasonStart().atYear(year);
            seasonEndsOn =
                    template.seasonEnd() == null ? null : template.seasonEnd().atYear(year);
            if (seasonStartsOn != null && seasonEndsOn != null && seasonEndsOn.isBefore(seasonStartsOn)) {
                seasonEndsOn = seasonEndsOn.plusYears(1);
            }
            if (BRL.equals(currency)) {
                hourlyRate = template.hourlyRate();
                cardFeePercent = template.cardFeePercent();
                targetMarginPercent = template.targetMarginPercent();
            }
        }
        ventures.lockFamily(workspaceId);
        if (limitReached(workspaceId)) {
            throw new VentureLimitReachedException();
        }
        UUID id = ventures.insert(
                workspaceId,
                request.name(),
                type,
                template == null ? null : template.key(),
                periodKind,
                seasonStartsOn,
                seasonEndsOn,
                currency,
                hourlyRate,
                cardFeePercent,
                targetMarginPercent,
                member.membershipId());
        List<String> steps = TemplateCatalog.BLANK_STEPS;
        if (template != null) {
            steps = template.steps();
            if (BRL.equals(currency)) {
                copyValues(workspaceId, id, template, currency);
            }
        }
        for (int i = 0; i < steps.size(); i++) {
            ventures.insertStep(workspaceId, id, steps.get(i), i);
        }
        events.publishEvent(new VentureChanged(workspaceId, id));
        return view(workspaceId, ventures.find(workspaceId, id).orElseThrow());
    }

    /**
     * Updates the project's fields, pricing, cost items, supplies, products and recipe lines by id (D1, D2, D5–D7).
     *
     * @throws VentureNotFoundException when the family has no such project
     * @throws VentureRejectedException when a field is wrong, an id is foreign or the version is stale
     */
    @Transactional
    VentureView update(WorkspaceMember member, UUID id, UpdateVentureRequest request) {
        UUID workspaceId = member.workspaceId();
        StoredVenture stored = ventures.find(workspaceId, id).orElseThrow(VentureNotFoundException::new);
        if (request.version() != stored.version()) {
            throw VentureRejectedException.versionConflict();
        }
        PeriodKind periodKind = request.periodKind() == null ? PeriodKind.MONTHLY : request.periodKind();
        BigDecimal hourlyRate = request.hourlyRate() == null ? BigDecimal.ZERO : request.hourlyRate();
        BigDecimal cardFeePercent = request.cardFeePercent() == null ? BigDecimal.ZERO : request.cardFeePercent();
        BigDecimal targetMarginPercent = request.targetMarginPercent() == null
                ? VentureValidation.DEFAULT_TARGET_MARGIN_PERCENT
                : request.targetMarginPercent();
        List<SupplyInput> supplies = request.supplies() == null ? List.of() : request.supplies();

        VentureValidation.projectName(request.name());
        VentureValidation.seasonDates(periodKind, request.seasonStartsOn(), request.seasonEndsOn());
        VentureValidation.itemCount(request.initialItems());
        VentureValidation.itemCount(request.fixedItems());
        VentureValidation.productCount(request.products());
        VentureValidation.pricing(hourlyRate, cardFeePercent, targetMarginPercent);
        VentureValidation.supplies(supplies, true);
        request.initialItems().forEach(VentureService::check);
        request.fixedItems().forEach(VentureService::check);
        List<ProductPlan> productPlans = new ArrayList<>(request.products().size());
        for (ProductInput product : request.products()) {
            VentureValidation.productName(product.name());
            productPlans.add(VentureValidation.productPlan(
                    product.costMode(),
                    product.unitVariableCost(),
                    product.unitPrice(),
                    product.resolvedPlannedUnits(),
                    product.recipeYield(),
                    product.lossPercent(),
                    product.labourMinutes(),
                    product.recipeLines(),
                    supplies.size()));
        }
        checkStartedOn(stored.status(), stored.closedOn(), request.startedOn(), today(member));

        VentureRepository.VentureIds owned = ventures.idsOf(workspaceId, id);
        checkOwnedIds(owned, supplies, request.products(), productPlans);

        Pricing pricing = new Pricing(hourlyRate, cardFeePercent, targetMarginPercent);
        List<ProductLine> resolved = ProductCosting.resolve(supplies, productPlans, pricing);
        VentureFigures preview = VentureCalculator.calculate(
                request.initialItems().stream()
                        .map(item -> new CostLine(item.amount()))
                        .toList(),
                request.fixedItems().stream()
                        .map(item -> new CostLine(item.amount()))
                        .toList(),
                resolved,
                pricing,
                periodKind);
        VentureValidation.figuresResult(preview);

        if (!ventures.update(
                workspaceId,
                id,
                request.name(),
                request.type(),
                request.startedOn(),
                periodKind,
                request.seasonStartsOn(),
                request.seasonEndsOn(),
                hourlyRate,
                cardFeePercent,
                targetMarginPercent,
                request.version(),
                clock.instant())) {
            throw VentureRejectedException.versionConflict();
        }
        ventures.clearItems(workspaceId, id);
        writeItems(
                workspaceId,
                id,
                VentureRepository.INITIAL,
                request.initialItems(),
                stored.initialItems(),
                stored.currency());
        writeItems(
                workspaceId,
                id,
                VentureRepository.FIXED_MONTHLY,
                request.fixedItems(),
                stored.fixedItems(),
                stored.currency());
        List<UUID> supplyIds = writeSupplies(workspaceId, id, supplies);
        List<UUID> productIds = writeProducts(
                workspaceId, id, request.products(), productPlans, resolved, stored.products(), stored.currency());
        writeRecipeLines(workspaceId, id, productIds, productPlans, supplyIds);
        ventures.deleteProductsNotIn(workspaceId, id, new HashSet<>(productIds));
        ventures.deleteSuppliesNotIn(workspaceId, id, new HashSet<>(supplyIds));
        events.publishEvent(new VentureChanged(workspaceId, id));
        return view(workspaceId, ventures.find(workspaceId, id).orElseThrow());
    }

    /**
     * Moves the project along the status table. Opening writes the start day, closing the end day; reopening a
     * closed project clears it and goes through the plan limit.
     *
     * @throws VentureNotFoundException when the family has no such project
     * @throws VentureRejectedException when the change is out of the table, a day is wrong or the version is stale
     * @throws VentureLimitReachedException when reopening would pass the Grátis limit
     */
    @Transactional
    VentureView changeStatus(WorkspaceMember member, UUID id, ChangeStatusRequest request) {
        UUID workspaceId = member.workspaceId();
        StoredVenture stored = ventures.find(workspaceId, id).orElseThrow(VentureNotFoundException::new);
        if (request.version() != stored.version()) {
            throw VentureRejectedException.versionConflict();
        }
        VentureStatus from = stored.status();
        VentureStatus to = request.status();
        if (!StatusTransition.allowed(from, to)) {
            throw VentureRejectedException.statusInvalid();
        }
        LocalDate today = today(member);
        LocalDate on = request.on() != null ? request.on() : today;
        if (on.isAfter(today)) {
            throw VentureRejectedException.startedOnInvalid("O dia não pode ser no futuro.");
        }
        LocalDate startedOn = stored.startedOn();
        LocalDate closedOn = null;
        if (from == VentureStatus.PLANNING) {
            startedOn = on;
        }
        if (to == VentureStatus.CLOSED) {
            closedOn = on;
            if (startedOn != null && on.isBefore(startedOn)) {
                throw VentureRejectedException.startedOnInvalid(
                        "O encerramento não pode ser antes do dia em que o projeto começou.");
            }
        }
        if (from == VentureStatus.CLOSED) {
            ventures.lockFamily(workspaceId);
            if (limitReached(workspaceId)) {
                throw new VentureLimitReachedException();
            }
        }
        if (!ventures.changeStatus(workspaceId, id, to, startedOn, closedOn, request.version(), clock.instant())) {
            throw VentureRejectedException.versionConflict();
        }
        if (from == VentureStatus.PLANNING && to == VentureStatus.ACTIVE) {
            events.publishEvent(new VentureActivated(
                    workspaceId, id, ventures.createdBy(workspaceId, id).orElse(null)));
        }
        if (to == VentureStatus.CLOSED) {
            events.publishEvent(new VentureClosed(workspaceId, id, member.userId()));
        }
        events.publishEvent(new VentureChanged(workspaceId, id));
        return view(workspaceId, ventures.find(workspaceId, id).orElseThrow());
    }

    /** Deletes the project with its items, supplies, products, recipe lines and steps. */
    @Transactional
    void delete(WorkspaceMember member, UUID id) {
        UUID workspaceId = member.workspaceId();
        if (!ventures.delete(workspaceId, id)) {
            throw new VentureNotFoundException();
        }
        events.publishEvent(new VentureDeleted(workspaceId, id, member.userId()));
        events.publishEvent(new VentureChanged(workspaceId, id));
    }

    /** The figures of the stored project: what the screen shows and what the actuals are measured against (9.2). */
    VentureFigures figuresOf(StoredVenture venture) {
        return figures(venture);
    }

    private void copyValues(UUID workspaceId, UUID id, Template template, String currency) {
        int position = 0;
        for (TemplateItem item : template.initial()) {
            ventures.insertItem(
                    workspaceId,
                    id,
                    VentureRepository.INITIAL,
                    null,
                    item.name(),
                    item.amount(),
                    currency,
                    true,
                    position++);
        }
        position = 0;
        for (TemplateItem item : template.fixed()) {
            ventures.insertItem(
                    workspaceId,
                    id,
                    VentureRepository.FIXED_MONTHLY,
                    null,
                    item.name(),
                    item.amount(),
                    currency,
                    true,
                    position++);
        }
        List<UUID> supplyIds = new ArrayList<>(template.supplies().size());
        position = 0;
        for (TemplateSupply supply : template.supplies()) {
            supplyIds.add(ventures.upsertSupply(
                    workspaceId,
                    id,
                    null,
                    supply.name(),
                    supply.kind(),
                    supply.unit(),
                    supply.packageQuantity(),
                    supply.packagePrice(),
                    position++));
        }
        position = 0;
        for (TemplateProduct product : template.products()) {
            UUID productId = ventures.upsertProduct(
                    workspaceId,
                    id,
                    null,
                    product.name(),
                    product.unitVariableCost(),
                    product.unitPrice(),
                    product.plannedUnits(),
                    currency,
                    true,
                    position++,
                    product.costMode(),
                    product.recipeYield(),
                    product.lossPercent(),
                    product.labourMinutes());
            if (product.costMode() == CostMode.RECIPE) {
                int linePosition = 0;
                for (TemplateRecipeLine line : product.recipeLines()) {
                    ventures.upsertRecipeLine(
                            workspaceId,
                            id,
                            productId,
                            null,
                            supplyIds.get(line.supplyIndex()),
                            line.quantity(),
                            line.per(),
                            linePosition++);
                }
            }
        }
    }

    private static void checkOwnedIds(
            VentureRepository.VentureIds owned,
            List<SupplyInput> supplies,
            List<ProductInput> products,
            List<ProductPlan> plans) {
        Set<UUID> seenSupplies = new HashSet<>();
        for (SupplyInput supply : supplies) {
            UUID supplyId = supply.id();
            if (supplyId != null && (!owned.supplyIds().contains(supplyId) || !seenSupplies.add(supplyId))) {
                throw VentureValidation.foreignItem();
            }
        }
        Set<UUID> seenProducts = new HashSet<>();
        for (int i = 0; i < products.size(); i++) {
            UUID productId = products.get(i).id();
            if (productId != null && (!owned.productIds().contains(productId) || !seenProducts.add(productId))) {
                throw VentureValidation.foreignItem();
            }
            ProductPlan plan = plans.get(i);
            if (plan.costMode() != CostMode.RECIPE) {
                continue;
            }
            Set<UUID> knownLines = productId == null
                    ? Set.of()
                    : owned.recipeLineIdsByProduct().getOrDefault(productId, Set.of());
            Set<UUID> seenLines = new HashSet<>();
            for (RecipeLineInput line : plan.lines()) {
                UUID lineId = line.id();
                if (lineId != null && (!knownLines.contains(lineId) || !seenLines.add(lineId))) {
                    throw VentureValidation.foreignItem();
                }
            }
        }
    }

    private void writeItems(
            UUID workspaceId,
            UUID id,
            String kind,
            List<CostItemInput> inputs,
            List<StoredVenture.Item> known,
            String currency) {
        Map<UUID, StoredVenture.Item> byId =
                known.stream().collect(Collectors.toMap(StoredVenture.Item::id, Function.identity()));
        Set<UUID> used = new HashSet<>();
        for (int i = 0; i < inputs.size(); i++) {
            CostItemInput input = inputs.get(i);
            StoredVenture.Item before = input.id() == null ? null : byId.get(input.id());
            UUID keep = before != null && used.add(before.id()) ? before.id() : null;
            boolean example = keep != null
                    && before.isExample()
                    && before.name().equals(input.name())
                    && before.amount().compareTo(input.amount()) == 0;
            ventures.insertItem(workspaceId, id, kind, keep, input.name(), input.amount(), currency, example, i);
        }
    }

    private List<UUID> writeSupplies(UUID workspaceId, UUID id, List<SupplyInput> inputs) {
        List<UUID> ids = new ArrayList<>(inputs.size());
        for (int i = 0; i < inputs.size(); i++) {
            SupplyInput input = inputs.get(i);
            ids.add(ventures.upsertSupply(
                    workspaceId,
                    id,
                    input.id(),
                    input.name(),
                    input.kind(),
                    input.unit(),
                    input.packageQuantity(),
                    input.packagePrice(),
                    i));
        }
        return ids;
    }

    private List<UUID> writeProducts(
            UUID workspaceId,
            UUID id,
            List<ProductInput> inputs,
            List<ProductPlan> plans,
            List<ProductLine> resolved,
            List<StoredVenture.Product> known,
            String currency) {
        Map<UUID, StoredVenture.Product> byId =
                known.stream().collect(Collectors.toMap(StoredVenture.Product::id, Function.identity()));
        List<UUID> ids = new ArrayList<>(inputs.size());
        for (int i = 0; i < inputs.size(); i++) {
            ProductInput input = inputs.get(i);
            ProductPlan plan = plans.get(i);
            ProductLine line = resolved.get(i);
            StoredVenture.Product before = input.id() == null ? null : byId.get(input.id());
            boolean example = before != null
                    && before.isExample()
                    && plan.costMode() == CostMode.MANUAL
                    && before.costMode() == CostMode.MANUAL
                    && before.name().equals(input.name())
                    && before.unitVariableCost().compareTo(line.unitVariableCost()) == 0
                    && before.unitPrice().compareTo(plan.unitPrice()) == 0
                    && before.plannedUnitsMonth() == plan.plannedUnitsMonth();
            Integer recipeYield = plan.costMode() == CostMode.RECIPE ? plan.recipeYield() : null;
            BigDecimal lossPercent =
                    plan.costMode() == CostMode.RECIPE ? plan.lossPercent() : VentureValidation.DEFAULT_LOSS_PERCENT;
            int labourMinutes = plan.costMode() == CostMode.RECIPE ? plan.labourMinutes() : 0;
            ids.add(ventures.upsertProduct(
                    workspaceId,
                    id,
                    input.id(),
                    input.name(),
                    line.unitVariableCost(),
                    plan.unitPrice(),
                    plan.plannedUnitsMonth(),
                    currency,
                    example,
                    i,
                    plan.costMode(),
                    recipeYield,
                    lossPercent,
                    labourMinutes));
        }
        return ids;
    }

    private void writeRecipeLines(
            UUID workspaceId, UUID ventureId, List<UUID> productIds, List<ProductPlan> plans, List<UUID> supplyIds) {
        for (int i = 0; i < productIds.size(); i++) {
            UUID productId = productIds.get(i);
            ProductPlan plan = plans.get(i);
            Set<UUID> keep = new HashSet<>();
            if (plan.costMode() == CostMode.RECIPE) {
                for (int j = 0; j < plan.lines().size(); j++) {
                    RecipeLineInput line = plan.lines().get(j);
                    UUID supplyId = supplyIds.get(line.supplyIndex());
                    UUID lineId = ventures.upsertRecipeLine(
                            workspaceId, ventureId, productId, line.id(), supplyId, line.quantity(), line.per(), j);
                    keep.add(lineId);
                }
            }
            ventures.deleteRecipeLinesNotIn(workspaceId, productId, keep);
        }
    }

    private static void check(CostItemInput item) {
        VentureValidation.itemName(item.name());
        VentureValidation.itemAmount(item.amount());
    }

    /** In planning there is no start day; after it there must be one, not in the future and not after the end. */
    private static void checkStartedOn(
            VentureStatus status, @Nullable LocalDate closedOn, @Nullable LocalDate startedOn, LocalDate today) {
        if (status == VentureStatus.PLANNING) {
            if (startedOn != null) {
                throw VentureRejectedException.startedOnInvalid(
                        "Um projeto em planejamento ainda não tem dia de início.");
            }
            return;
        }
        if (startedOn == null) {
            throw VentureRejectedException.startedOnInvalid("Informe o dia em que o projeto começou.");
        }
        if (startedOn.isAfter(today)) {
            throw VentureRejectedException.startedOnInvalid("O dia de início não pode ser no futuro.");
        }
        if (closedOn != null && startedOn.isAfter(closedOn)) {
            throw VentureRejectedException.startedOnInvalid("O dia de início não pode ser depois do encerramento.");
        }
    }

    /** Whether a new open project would pass the Grátis limit (D7). Counts the projects as they are now. */
    private boolean limitReached(UUID workspaceId) {
        return plans.legalSetEnabled()
                && plans.current(workspaceId).key() == PlanKey.FREE
                && ventures.countOpen(workspaceId) >= FREE_ACTIVE_VENTURES;
    }

    private LocalDate today(WorkspaceMember member) {
        return LocalDate.ofInstant(clock.instant(), member.timezone());
    }

    private static boolean canManage(WorkspaceMember member) {
        return member.role() == Role.OWNER || member.role() == Role.ADULT;
    }

    private static VentureSummary summary(StoredVenture venture) {
        VentureFigures figures = figures(venture);
        Currency currency = Currency.getInstance(venture.currency());
        return new VentureSummary(
                venture.id(),
                venture.name(),
                venture.type(),
                venture.status(),
                venture.startedOn(),
                venture.closedOn(),
                venture.periodKind(),
                Money.of(figures.monthlyProfit(), currency),
                figures.paybackState(),
                figures.paybackMonths(),
                figures.paybackUnits(),
                venture.hasExamples(),
                venture.version());
    }

    private VentureView view(UUID workspaceId, StoredVenture venture) {
        VentureFigures figures = figures(venture);
        VentureValidation.figuresResult(figures);
        Currency currency = Currency.getInstance(venture.currency());
        Map<UUID, Integer> saleCounts =
                venture.products().isEmpty() ? Map.of() : ledger.ventureSaleCounts(workspaceId, venture.id());
        List<StepView> steps = new ArrayList<>();
        for (StoredVenture.Step step : venture.steps()) {
            steps.add(new StepView(step.id(), step.title(), step.position(), step.doneAt()));
        }
        return new VentureView(
                venture.id(),
                venture.name(),
                venture.type(),
                venture.templateKey(),
                venture.status(),
                venture.startedOn(),
                venture.closedOn(),
                venture.periodKind(),
                venture.seasonStartsOn(),
                venture.seasonEndsOn(),
                venture.currency(),
                money2(venture.hourlyRate(), currency),
                percent1(venture.cardFeePercent()),
                percent1(venture.targetMarginPercent()),
                venture.supplies().stream()
                        .map(supply -> new SupplyView(
                                supply.id(),
                                supply.name(),
                                supply.kind(),
                                supply.unit(),
                                qty3(supply.packageQuantity()),
                                money2(supply.packagePrice(), currency)))
                        .toList(),
                venture.initialItems().stream()
                        .map(item -> itemView(item, currency))
                        .toList(),
                venture.fixedItems().stream()
                        .map(item -> itemView(item, currency))
                        .toList(),
                venture.products().stream()
                        .map(product -> new ProductView(
                                product.id(),
                                product.name(),
                                money2(product.unitVariableCost(), currency),
                                money2(product.unitPrice(), currency),
                                product.plannedUnitsMonth(),
                                product.isExample(),
                                product.costMode(),
                                product.recipeYield(),
                                percent1(product.lossPercent()),
                                product.labourMinutes(),
                                product.recipeLines().stream()
                                        .map(line -> new RecipeLineView(
                                                line.id(), line.supplyId(), qty3(line.quantity()), line.per()))
                                        .toList(),
                                saleCounts.getOrDefault(product.id(), 0)))
                        .toList(),
                steps,
                FiguresView.of(figures, currency),
                venture.version());
    }

    private static CostItemView itemView(StoredVenture.Item item, Currency currency) {
        return new CostItemView(item.id(), item.name(), money2(item.amount(), currency), item.isExample());
    }

    private static Money money2(BigDecimal value, Currency currency) {
        return Money.of(value.setScale(2, RoundingMode.HALF_EVEN), currency);
    }

    private static String percent1(BigDecimal value) {
        return value.setScale(1, RoundingMode.HALF_EVEN).toPlainString();
    }

    private static String qty3(BigDecimal value) {
        return value.setScale(3, RoundingMode.HALF_EVEN).toPlainString();
    }

    private static TemplatesView.TemplateView templateView(Template template, Currency brl, int year) {
        Pricing pricing = new Pricing(template.hourlyRate(), template.cardFeePercent(), template.targetMarginPercent());
        VentureFigures figures = VentureCalculator.calculate(
                template.initial().stream()
                        .map(item -> new CostLine(item.amount()))
                        .toList(),
                template.fixed().stream()
                        .map(item -> new CostLine(item.amount()))
                        .toList(),
                template.products().stream()
                        .map(product -> {
                            BigDecimal labour = product.costMode() == CostMode.RECIPE && product.recipeYield() != null
                                    ? RecipeCalculator.labourPerUnit(
                                            template.hourlyRate(), product.labourMinutes(), product.recipeYield())
                                    : BigDecimal.ZERO;
                            return new ProductLine(
                                    product.unitVariableCost(), product.unitPrice(), product.plannedUnits(), labour);
                        })
                        .toList(),
                pricing,
                template.periodKind());
        LocalDate seasonStartsOn =
                template.seasonStart() == null ? null : template.seasonStart().atYear(year);
        LocalDate seasonEndsOn =
                template.seasonEnd() == null ? null : template.seasonEnd().atYear(year);
        if (seasonStartsOn != null && seasonEndsOn != null && seasonEndsOn.isBefore(seasonStartsOn)) {
            seasonEndsOn = seasonEndsOn.plusYears(1);
        }
        return new TemplatesView.TemplateView(
                template.key(),
                template.name(),
                template.type(),
                template.periodKind(),
                seasonStartsOn,
                seasonEndsOn,
                template.initial().stream().map(item -> templateItem(item, brl)).toList(),
                template.fixed().stream().map(item -> templateItem(item, brl)).toList(),
                template.products().stream()
                        .map(product -> new TemplatesView.TemplateProductView(
                                product.name(),
                                money2(product.unitVariableCost(), brl),
                                money2(product.unitPrice(), brl),
                                product.plannedUnits()))
                        .toList(),
                template.steps(),
                FiguresView.of(figures, brl));
    }

    private static TemplatesView.TemplateItemView templateItem(TemplateItem item, Currency brl) {
        return new TemplatesView.TemplateItemView(item.name(), money2(item.amount(), brl));
    }

    private static VentureFigures figures(StoredVenture venture) {
        Pricing pricing = new Pricing(venture.hourlyRate(), venture.cardFeePercent(), venture.targetMarginPercent());
        return VentureCalculator.calculate(
                venture.initialItems().stream()
                        .map(item -> new CostLine(item.amount()))
                        .toList(),
                venture.fixedItems().stream()
                        .map(item -> new CostLine(item.amount()))
                        .toList(),
                venture.products().stream()
                        .map(product -> {
                            BigDecimal labour = product.costMode() == CostMode.RECIPE && product.recipeYield() != null
                                    ? RecipeCalculator.labourPerUnit(
                                            venture.hourlyRate(), product.labourMinutes(), product.recipeYield())
                                    : BigDecimal.ZERO;
                            return new ProductLine(
                                    product.unitVariableCost(),
                                    product.unitPrice(),
                                    product.plannedUnitsMonth(),
                                    labour);
                        })
                        .toList(),
                pricing,
                venture.periodKind());
    }
}
