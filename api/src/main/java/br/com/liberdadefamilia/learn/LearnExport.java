package br.com.liberdadefamilia.learn;

import java.util.List;
import java.util.UUID;

/** Reads a member's stored learning progress for personal LGPD export, regardless of module toggle. */
public interface LearnExport {

    /** Returns every lesson completion recorded for this membership in the workspace. */
    List<ExportedLessonProgress> of(UUID workspaceId, UUID membershipId);
}
