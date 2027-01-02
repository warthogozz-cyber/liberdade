package br.com.liberdadefamilia.builder;

import java.util.UUID;

/** Published when a family's Construtor board is created, updated, duplicated, archived, or unarchived. */
public record BuilderBoardChanged(UUID workspaceId, UUID boardId) {}
