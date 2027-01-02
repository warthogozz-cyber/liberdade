package br.com.liberdadefamilia.learn.internal;

import br.com.liberdadefamilia.learn.LearnLessonCompleted;
import br.com.liberdadefamilia.learn.LearnProgressChanged;
import br.com.liberdadefamilia.learn.domain.LearningCatalog;
import br.com.liberdadefamilia.learn.internal.LearnViews.LearnProgressView;
import br.com.liberdadefamilia.learn.internal.LearnViews.LessonProgressItem;
import br.com.liberdadefamilia.learn.internal.LearnViews.LessonProgressView;
import br.com.liberdadefamilia.learn.internal.LearnViews.TrackProgressView;
import br.com.liberdadefamilia.workspace.WorkspaceMember;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Manages each member's personal learning lesson progress (idempotent writes, member-scoped reads). */
@Service
class LearnProgressService {

    private final LearnProgressRepository repository;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    LearnProgressService(LearnProgressRepository repository, ApplicationEventPublisher events, Clock clock) {
        this.repository = repository;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    LearnProgressView progress(WorkspaceMember member) {
        List<LearnProgressRepository.Row> rows = repository.findAll(member.workspaceId(), member.membershipId());
        Map<String, List<LessonProgressItem>> byTrack = new HashMap<>();
        int totalCompleted = 0;
        for (LearnProgressRepository.Row row : rows) {
            if (!LearningCatalog.contains(row.trackSlug(), row.lessonSlug())) {
                continue;
            }
            byTrack.computeIfAbsent(row.trackSlug(), k -> new ArrayList<>())
                    .add(new LessonProgressItem(row.lessonSlug(), row.completedAt()));
            totalCompleted++;
        }
        List<TrackProgressView> tracks = LearningCatalog.tracks().stream()
                .map(track -> {
                    List<LessonProgressItem> done = byTrack.getOrDefault(track.slug(), List.of());
                    int total = track.lessons().size();
                    return new TrackProgressView(
                            track.slug(), total, done.size(), done.size() == total, List.copyOf(done));
                })
                .toList();
        return new LearnProgressView(LearningCatalog.totalLessons(), totalCompleted, tracks);
    }

    @Transactional
    LessonProgressView complete(WorkspaceMember member, String trackSlug, String lessonSlug) {
        requireKnownLesson(trackSlug, lessonSlug);
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        boolean inserted =
                repository.insertIfAbsent(member.workspaceId(), member.membershipId(), trackSlug, lessonSlug, now);
        Instant completedAt = inserted
                ? now
                : repository.completedAt(member.workspaceId(), member.membershipId(), trackSlug, lessonSlug);
        if (inserted) {
            events.publishEvent(
                    new LearnLessonCompleted(member.workspaceId(), member.membershipId(), trackSlug, lessonSlug));
            events.publishEvent(new LearnProgressChanged(member.workspaceId(), member.membershipId()));
        }
        return new LessonProgressView(trackSlug, lessonSlug, completedAt);
    }

    @Transactional
    void uncomplete(WorkspaceMember member, String trackSlug, String lessonSlug) {
        requireKnownLesson(trackSlug, lessonSlug);
        boolean deleted = repository.delete(member.workspaceId(), member.membershipId(), trackSlug, lessonSlug);
        if (deleted) {
            events.publishEvent(new LearnProgressChanged(member.workspaceId(), member.membershipId()));
        }
    }

    @Transactional(readOnly = true)
    int completedLessonsCount(UUID workspaceId, UUID membershipId) {
        int count = 0;
        for (LearnProgressRepository.Row row : repository.findAll(workspaceId, membershipId)) {
            if (LearningCatalog.contains(row.trackSlug(), row.lessonSlug())) {
                count++;
            }
        }
        return count;
    }

    @Transactional(readOnly = true)
    int completedTrackCount(UUID workspaceId, UUID membershipId) {
        Map<String, Set<String>> completedByTrack = new HashMap<>();
        for (LearnProgressRepository.Row row : repository.findAll(workspaceId, membershipId)) {
            if (LearningCatalog.contains(row.trackSlug(), row.lessonSlug())) {
                completedByTrack
                        .computeIfAbsent(row.trackSlug(), k -> new HashSet<>())
                        .add(row.lessonSlug());
            }
        }
        int tracksDone = 0;
        for (LearningCatalog.Track track : LearningCatalog.tracks()) {
            if (completedByTrack.getOrDefault(track.slug(), Set.of()).size()
                    == track.lessons().size()) {
                tracksDone++;
            }
        }
        return tracksDone;
    }

    private static void requireKnownLesson(String trackSlug, String lessonSlug) {
        if (!LearningCatalog.contains(trackSlug, lessonSlug)) {
            throw LearnNotFoundException.lesson();
        }
    }
}
