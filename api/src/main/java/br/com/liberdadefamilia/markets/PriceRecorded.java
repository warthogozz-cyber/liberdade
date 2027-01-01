package br.com.liberdadefamilia.markets;

import java.util.UUID;

/**
 * The family recorded a quick price without an NFC-e receipt. Published inside the transaction that wrote it. Carries
 * ids only — never the price, product name or coordinates.
 */
public record PriceRecorded(UUID workspaceId, UUID priceId, UUID marketId, UUID productId, UUID actorUserId) {}
