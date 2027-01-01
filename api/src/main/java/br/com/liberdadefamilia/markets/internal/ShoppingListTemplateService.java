package br.com.liberdadefamilia.markets.internal;

import br.com.liberdadefamilia.markets.ShoppingListChanged;
import br.com.liberdadefamilia.markets.domain.ProductUnit;
import br.com.liberdadefamilia.markets.internal.MarketViews.ApplyTemplateView;
import br.com.liberdadefamilia.markets.internal.MarketViews.CreateTemplateRequest;
import br.com.liberdadefamilia.markets.internal.MarketViews.ListTemplateItemView;
import br.com.liberdadefamilia.markets.internal.MarketViews.ListTemplateView;
import br.com.liberdadefamilia.markets.internal.MarketViews.ListTemplatesView;
import br.com.liberdadefamilia.markets.internal.MarketViews.TemplateItemInput;
import br.com.liberdadefamilia.markets.internal.MarketViews.UpdateTemplateRequest;
import br.com.liberdadefamilia.markets.internal.ShoppingListRepository.ItemRow;
import br.com.liberdadefamilia.markets.internal.ShoppingListTemplateRepository.NewItem;
import br.com.liberdadefamilia.markets.internal.ShoppingListTemplateRepository.TemplateItemRow;
import br.com.liberdadefamilia.markets.internal.ShoppingListTemplateRepository.TemplateRow;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reusable shopping list templates. Keeps no log and no audit: template contents are everyday family business, matching
 * {@link ShoppingListService}.
 */
@Service
class ShoppingListTemplateService {

    static final int MAX_TEMPLATES = 20;
    static final int MAX_TEMPLATE_ITEMS = 100;
    private static final int NAME_MAX = 60;
    private static final Pattern DECIMAL = Pattern.compile(MarketViews.QUANTITY_PATTERN);

    private final ShoppingListTemplateRepository templates;
    private final ShoppingListRepository list;
    private final ProductRepository products;
    private final ApplicationEventPublisher events;

    ShoppingListTemplateService(
            ShoppingListTemplateRepository templates,
            ShoppingListRepository list,
            ProductRepository products,
            ApplicationEventPublisher events) {
        this.templates = templates;
        this.list = list;
        this.products = products;
        this.events = events;
    }

    @Transactional(readOnly = true)
    ListTemplatesView listAll(UUID workspaceId) {
        return new ListTemplatesView(templates.findAll(workspaceId).stream()
                .map(ShoppingListTemplateService::toView)
                .toList());
    }

    @Transactional
    ListTemplateView create(UUID workspaceId, UUID membershipId, CreateTemplateRequest request) {
        String name = normalizeName(request.name());
        boolean fromCurrent = Boolean.TRUE.equals(request.fromCurrentList());
        if (fromCurrent && request.items() != null) {
            throw TemplateException.itemsInvalid();
        }
        list.lockAdds(workspaceId);
        if (templates.count(workspaceId) >= MAX_TEMPLATES) {
            throw TemplateException.limitReached();
        }
        if (templates.existsByName(workspaceId, name, null)) {
            throw TemplateException.nameTaken();
        }
        List<NewItem> items = fromCurrent
                ? itemsFromCurrentList(workspaceId)
                : validateItems(workspaceId, request.items() == null ? List.of() : request.items());
        UUID id = templates.create(workspaceId, name, membershipId);
        if (!items.isEmpty()) {
            templates.replaceItems(workspaceId, id, items);
        }
        return toView(templates.findById(workspaceId, id).orElseThrow(TemplateException::notFound));
    }

    @Transactional
    ListTemplateView update(UUID workspaceId, UUID id, UpdateTemplateRequest request) {
        list.lockAdds(workspaceId);
        if (templates.findById(workspaceId, id).isEmpty()) {
            throw TemplateException.notFound();
        }
        boolean nameChanged = false;
        if (request.name() != null) {
            String name = normalizeName(request.name());
            if (templates.existsByName(workspaceId, name, id)) {
                throw TemplateException.nameTaken();
            }
            templates.updateName(workspaceId, id, name);
            nameChanged = true;
        }
        if (request.items() != null) {
            List<NewItem> items = validateItems(workspaceId, request.items());
            templates.replaceItems(workspaceId, id, items);
            if (!nameChanged) {
                templates.touch(workspaceId, id);
            }
        }
        return toView(templates.findById(workspaceId, id).orElseThrow(TemplateException::notFound));
    }

    @Transactional
    void delete(UUID workspaceId, UUID id) {
        list.lockAdds(workspaceId);
        if (!templates.delete(workspaceId, id)) {
            throw TemplateException.notFound();
        }
    }

    /**
     * Merges missing template items into the active list under {@code list.lockAdds(ws)}. Existing items keep their
     * quantity and checked state. Fails atomically with {@code 422 list.full} if the new items would push the active
     * list past {@link ShoppingListService#MAX_ITEMS}.
     */
    @Transactional
    ApplyTemplateView apply(UUID workspaceId, UUID membershipId, UUID templateId) {
        list.lockAdds(workspaceId);
        TemplateRow template = templates.findById(workspaceId, templateId).orElseThrow(TemplateException::notFound);
        List<ItemRow> currentItems = list.items(workspaceId);
        Set<UUID> existingProductIds = new HashSet<>();
        for (ItemRow row : currentItems) {
            existingProductIds.add(row.productId());
        }
        List<TemplateItemRow> toAdd = new ArrayList<>();
        for (TemplateItemRow item : template.items()) {
            if (!existingProductIds.contains(item.productId())) {
                toAdd.add(item);
            }
        }
        if (currentItems.size() + toAdd.size() > ShoppingListService.MAX_ITEMS) {
            throw ShoppingListException.full();
        }
        int addedCount = 0;
        for (TemplateItemRow item : toAdd) {
            addedCount +=
                    templates.insertListItemIfAbsent(workspaceId, item.productId(), item.quantity(), membershipId);
        }
        if (addedCount > 0) {
            events.publishEvent(new ShoppingListChanged(workspaceId));
        }
        int skippedCount = template.items().size() - addedCount;
        return new ApplyTemplateView(templateId, addedCount, skippedCount);
    }

    private List<NewItem> itemsFromCurrentList(UUID workspaceId) {
        List<ItemRow> current = list.items(workspaceId);
        if (current.isEmpty()) {
            throw TemplateException.itemsInvalid();
        }
        if (current.size() > MAX_TEMPLATE_ITEMS) {
            throw TemplateException.tooManyItems();
        }
        List<NewItem> items = new ArrayList<>(current.size());
        for (int i = 0; i < current.size(); i++) {
            ItemRow row = current.get(i);
            items.add(new NewItem(row.productId(), row.quantity(), i));
        }
        return items;
    }

    private List<NewItem> validateItems(UUID workspaceId, List<TemplateItemInput> rawItems) {
        if (rawItems.size() > MAX_TEMPLATE_ITEMS) {
            throw TemplateException.tooManyItems();
        }
        Set<UUID> seen = new HashSet<>();
        List<NewItem> items = new ArrayList<>(rawItems.size());
        for (int i = 0; i < rawItems.size(); i++) {
            TemplateItemInput input = rawItems.get(i);
            if (!seen.add(input.productId())) {
                throw TemplateException.itemsInvalid();
            }
            BigDecimal quantity = parseQuantity(input.quantity());
            if (!products.exists(workspaceId, input.productId())) {
                throw new ProductNotFoundException();
            }
            items.add(new NewItem(input.productId(), quantity, i));
        }
        return items;
    }

    private static String normalizeName(String raw) {
        String name = raw.strip();
        if (name.isEmpty() || name.codePointCount(0, name.length()) > NAME_MAX) {
            throw TemplateException.nameInvalid();
        }
        return name;
    }

    private static BigDecimal parseQuantity(String text) {
        if (!DECIMAL.matcher(text).matches()) {
            throw TemplateException.itemsInvalid();
        }
        BigDecimal value = new BigDecimal(text);
        if (value.signum() <= 0) {
            throw TemplateException.itemsInvalid();
        }
        return value;
    }

    private static ListTemplateView toView(TemplateRow row) {
        return new ListTemplateView(
                row.id(),
                row.name(),
                row.createdAt(),
                row.updatedAt(),
                row.items().stream()
                        .map(item -> new ListTemplateItemView(
                                item.productId(),
                                item.name(),
                                ProductUnit.valueOf(item.unit()),
                                item.quantity().stripTrailingZeros().toPlainString(),
                                item.position()))
                        .toList());
    }
}
