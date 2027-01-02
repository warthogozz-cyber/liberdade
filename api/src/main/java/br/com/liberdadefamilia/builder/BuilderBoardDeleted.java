package br.com.liberdadefamilia.builder;

import java.util.UUID;

/** Published when a family's Construtor board is permanently deleted (audited as {@code BOARD}, relayed via SSE). */
public record BuilderBoardDeleted(UUID workspaceId, UUID boardId, UUID actorUserId) {}
