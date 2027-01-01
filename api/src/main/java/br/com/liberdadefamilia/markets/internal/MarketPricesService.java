package br.com.liberdadefamilia.markets.internal;

import br.com.liberdadefamilia.markets.domain.FamilyRef;
import br.com.liberdadefamilia.markets.domain.MarketRef;
import br.com.liberdadefamilia.markets.domain.OsmRef;
import br.com.liberdadefamilia.markets.domain.ProductUnit;
import br.com.liberdadefamilia.markets.internal.MarketViews.FamilyProductView;
import br.com.liberdadefamilia.markets.internal.MarketViews.FamilyProductsView;
import br.com.liberdadefamilia.markets.internal.MarketViews.LastPriceView;
import br.com.liberdadefamilia.markets.internal.MarketViews.PriceView;
import br.com.liberdadefamilia.markets.internal.MarketViews.PricesView;
import br.com.liberdadefamilia.markets.internal.ProductRepository.ProductRow;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The prices on the market card and the family's products (D12). */
@Service
class MarketPricesService {

    static final int MAX_PRICES = 200;
    static final int MAX_PRODUCTS = 50;
    private static final int PRICE_SCALE = 4;

    private final MarketRepository markets;
    private final PriceRepository prices;
    private final ProductRepository products;

    MarketPricesService(MarketRepository markets, PriceRepository prices, ProductRepository products) {
        this.markets = markets;
        this.prices = prices;
        this.products = products;
    }

    /**
     * The last price of each product at the market. An {@code osm-…} market the family never used has no row, so no
     * prices.
     *
     * @throws MarketNotFoundException when the reference is not one, or is a family id the family does not have
     */
    @Transactional(readOnly = true)
    PricesView prices(UUID workspaceId, String refText) {
        MarketRef ref = MarketRef.parse(refText).orElseThrow(MarketNotFoundException::new);
        MarketRow row = markets.findByRef(workspaceId, ref).orElse(null);
        if (row == null) {
            return switch (ref) {
                case OsmRef ignored -> new PricesView(List.of());
                case FamilyRef ignored -> throw new MarketNotFoundException();
            };
        }
        return new PricesView(prices.latestByMarket(workspaceId, row.id(), MAX_PRICES).stream()
                .map(each -> new PriceView(
                        each.productId(),
                        each.name(),
                        each.unit(),
                        each.unitPrice()
                                .setScale(PRICE_SCALE, RoundingMode.HALF_EVEN)
                                .toPlainString(),
                        each.observedOn()))
                .toList());
    }

    @Transactional(readOnly = true)
    FamilyProductsView products(UUID workspaceId, String q) {
        var found = products.search(workspaceId, q.strip(), MAX_PRODUCTS);
        Map<UUID, PriceRepository.LatestPrice> latest = prices.latestOverall(
                workspaceId, found.stream().map(ProductRow::id).toList());
        return new FamilyProductsView(found.stream()
                .map(each -> {
                    PriceRepository.LatestPrice price = latest.get(each.id());
                    LastPriceView lastPrice = price == null
                            ? null
                            : new LastPriceView(
                                    price.unitPrice()
                                            .setScale(PRICE_SCALE, RoundingMode.HALF_EVEN)
                                            .toPlainString(),
                                    ProductUnit.valueOf(price.unit()),
                                    price.observedOn(),
                                    price.marketName());
                    return new FamilyProductView(each.id(), each.name(), each.unit(), each.gtin(), lastPrice);
                })
                .toList());
    }
}
