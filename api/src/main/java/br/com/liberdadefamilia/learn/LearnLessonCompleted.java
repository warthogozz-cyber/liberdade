package br.com.liberdadefamilia.learn;

import java.util.UUID;

/** Published only when a lesson is newly marked as completed (never on idempotent re-PUT). */
public record LearnLessonCompleted(UUID workspaceId, UUID membershipId, String trackSlug, String lessonSlug) {}
