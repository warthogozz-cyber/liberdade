package br.com.liberdadefamilia.learn;

import java.util.UUID;

/** Published when a lesson row is actually inserted or deleted for a member. */
public record LearnProgressChanged(UUID workspaceId, UUID membershipId) {}
