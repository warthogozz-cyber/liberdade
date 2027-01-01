package br.com.liberdadefamilia.learn.internal;

import br.com.liberdadefamilia.learn.LearnFacts;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Implements {@link LearnFacts} for the gamification module. */
@Service
class LearnFactsService implements LearnFacts {

    private final LearnProgressService progress;

    LearnFactsService(LearnProgressService progress) {
        this.progress = progress;
    }

    @Override
    public int completedLessonsCount(UUID workspaceId, UUID membershipId) {
        return progress.completedLessonsCount(workspaceId, membershipId);
    }

    @Override
    public int completedTrackCount(UUID workspaceId, UUID membershipId) {
        return progress.completedTrackCount(workspaceId, membershipId);
    }
}
