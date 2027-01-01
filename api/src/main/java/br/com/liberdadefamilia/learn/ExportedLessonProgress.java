package br.com.liberdadefamilia.learn;

import java.time.Instant;

/** A single completed lesson row for the member's personal LGPD export. */
public record ExportedLessonProgress(String trackSlug, String lessonSlug, Instant completedAt) {}
