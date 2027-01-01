package br.com.liberdadefamilia.markets.internal;

import br.com.liberdadefamilia.markets.PriceRecorded;
import br.com.liberdadefamilia.markets.domain.FamilyRef;
import br.com.liberdadefamilia.markets.domain.MarketRef;
import br.com.liberdadefamilia.markets.domain.OsmRef;
import br.com.liberdadefamilia.markets.domain.ProductLookup;
import br.com.liberdadefamilia.markets.domain.ProductMatcher;
import br.com.liberdadefamilia.markets.domain.ProductMatcher.Existing;
import br.com.liberdadefamilia.markets.domain.ProductUnit;
import br.com.liberdadefamilia.markets.domain.TextNorm;
import br.com.liberdadefamilia.markets.internal.MarketViews.QuickPriceView;
import br.com.liberdadefamilia.markets.internal.MarketViews.RecordQuickPriceRequest;
import br.com.liberdadefamilia.markets.internal.ProductRepository.ProductRow;
import br.com.liberdadefamilia.workspace.WorkspaceMember;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records a quick price without an NFC-e receipt inside {@code price_records} ({@code receipt_id = NULL}). Nothing
 * sensitive (price, product name or coordinates) is ever logged or put in the emitted event.
 */
@Service
class QuickPriceService {

    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");
    private static final Pattern DECIMAL = Pattern.compile(MarketViews.QUANTITY_PATTERN);
    private static final int MAX_NAME = 80;
    private static final int UNIT_PRICE_SCALE = 4;
    private static final String SOURCE_QUICK = "QUICK";

    private final MarketRepository markets;
    private final ProductRepository products;
    private final ShoppingListRepository list;
    private final PriceRepository prices;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    QuickPriceService(
            MarketRepository markets,
            ProductRepository products,
            ShoppingListRepository list,
            PriceRepository prices,
            ApplicationEventPublisher events,
            Clock clock) {
        this.markets = markets;
        this.products = products;
        this.list = list;
        this.prices = prices;
        this.events = events;
        this.clock = clock;
    }

    private record MarketTarget(UUID id, String ref) {}

    private record ProductTarget(UUID id, String name) {}

    @Transactional
    QuickPriceView record(WorkspaceMember member, RecordQuickPriceRequest req) {
        UUID workspaceId = member.workspaceId();
        if (req.unit() == null) {
            throw QuickPriceException.priceInvalid();
        }
        if ((req.productId() == null) == (req.newProductName() == null)) {
            throw QuickPriceException.productRequired();
        }
        String strippedName =
                req.newProductName() == null ? null : req.newProductName().strip();
        if (strippedName != null
                && (strippedName.isEmpty()
                        || strippedName.length() > MAX_NAME
                        || TextNorm.normalize(strippedName).isEmpty())) {
            throw QuickPriceException.productRequired();
        }
        BigDecimal unitPrice = positiveDecimal(req.unitPrice(), QuickPriceException::priceInvalid);
        BigDecimal quantity =
                req.quantity() == null ? null : positiveDecimal(req.quantity(), QuickPriceException::quantityInvalid);
        LocalDate observedOn = observedOn(req.observedOn());
        MarketRef marketRef = MarketRef.parse(req.marketRef()).orElseThrow(MarketNotFoundException::new);

        list.lockAdds(workspaceId);

        MarketTarget market = resolveMarket(member, marketRef);
        ProductTarget product = resolveProduct(workspaceId, market.id(), req.productId(), strippedName, req.unit());

        UUID priceId = prices.insert(
                workspaceId,
                market.id(),
                product.id(),
                null,
                observedOn,
                req.unit().name(),
                quantity,
                unitPrice,
                member.membershipId());

        events.publishEvent(new PriceRecorded(workspaceId, priceId, market.id(), product.id(), member.userId()));

        String formattedQuantity =
                quantity == null ? null : quantity.stripTrailingZeros().toPlainString();
        String formattedPrice =
                unitPrice.setScale(UNIT_PRICE_SCALE, RoundingMode.HALF_EVEN).toPlainString();
        return new QuickPriceView(
                priceId,
                market.ref(),
                product.id(),
                product.name(),
                req.unit(),
                formattedQuantity,
                formattedPrice,
                observedOn,
                SOURCE_QUICK);
    }

    private LocalDate observedOn(@Nullable LocalDate requested) {
        LocalDate today = clock.instant().atZone(SAO_PAULO).toLocalDate();
        LocalDate chosen = requested == null ? today : requested;
        if (chosen.isAfter(today)) {
            throw QuickPriceException.dateInvalid();
        }
        return chosen;
    }

    private MarketTarget resolveMarket(WorkspaceMember member, MarketRef ref) {
        UUID workspaceId = member.workspaceId();
        UUID id = switch (ref) {
            case OsmRef osm -> markets.ensureOsmRow(workspaceId, osm, member.membershipId());
            case FamilyRef family ->
                markets.findByRef(workspaceId, family).map(MarketRow::id).orElseThrow(MarketNotFoundException::new);
        };
        MarketRow row = markets.findByRef(workspaceId, new FamilyRef(id)).orElseThrow(MarketNotFoundException::new);
        if (row.archivedAt() != null) {
            throw MarketRuleException.archived();
        }
        return new MarketTarget(id, ref instanceof OsmRef osm ? osm.asText() : id.toString());
    }

    private ProductTarget resolveProduct(
            UUID workspaceId, UUID marketId, @Nullable UUID productId, @Nullable String name, ProductUnit unit) {
        if (productId != null) {
            ProductRow found = products.find(workspaceId, productId).orElseThrow(ProductNotFoundException::new);
            return new ProductTarget(found.id(), found.name());
        }
        String norm = TextNorm.normalize(name);
        ProductLookup known = new ProductLookup() {
            @Override
            public Optional<UUID> byGtin(String gtin) {
                return products.byGtin(workspaceId, gtin);
            }

            @Override
            public Optional<UUID> byAlias(String descriptionNorm) {
                return products.byAlias(workspaceId, marketId, descriptionNorm);
            }
        };
        if (ProductMatcher.match(null, norm, known) instanceof Existing existing) {
            ProductRow found =
                    products.find(workspaceId, existing.productId()).orElseThrow(ProductNotFoundException::new);
            return new ProductTarget(found.id(), found.name());
        }
        Optional<UUID> byName = products.findByNormalizedName(workspaceId, norm);
        if (byName.isPresent()) {
            ProductRow found = products.find(workspaceId, byName.get()).orElseThrow(ProductNotFoundException::new);
            return new ProductTarget(found.id(), found.name());
        }
        UUID created = products.create(workspaceId, name, unit);
        if (products.addAlias(workspaceId, marketId, norm, created)) {
            return new ProductTarget(created, name);
        }
        // Another save raced between lookup and alias creation: reuse its product and drop ours.
        products.discard(workspaceId, created);
        UUID winner = products.byAlias(workspaceId, marketId, norm).orElseThrow();
        ProductRow found = products.find(workspaceId, winner).orElseThrow(ProductNotFoundException::new);
        return new ProductTarget(found.id(), found.name());
    }

    private static BigDecimal positiveDecimal(@Nullable String text, Supplier<QuickPriceException> error) {
        if (text == null || !DECIMAL.matcher(text).matches()) {
            throw error.get();
        }
        BigDecimal value = new BigDecimal(text);
        if (value.signum() <= 0) {
            throw error.get();
        }
        return value;
    }
}
