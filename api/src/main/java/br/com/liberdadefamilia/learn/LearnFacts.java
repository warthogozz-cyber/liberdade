package br.com.liberdadefamilia.learn;

import java.util.UUID;

/** Read-only facts about a member's learning progress consumed by gamification. */
public interface LearnFacts {

    /** Total number of distinct lessons completed by the member in the workspace. */
    int completedLessonsCount(UUID workspaceId, UUID membershipId);

    /** Total number of tracks where every lesson in {@code LearningCatalog} is completed by the member. */
    int completedTrackCount(UUID workspaceId, UUID membershipId);
}
