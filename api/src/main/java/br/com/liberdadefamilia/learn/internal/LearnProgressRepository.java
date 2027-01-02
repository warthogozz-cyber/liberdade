package br.com.liberdadefamilia.learn.internal;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Per-workspace, per-member lesson completion rows in {@code learning_lesson_progress}. */
@Repository
class LearnProgressRepository {

    record Row(String trackSlug, String lessonSlug, Instant completedAt) {}

    private final JdbcClient jdbc;

    LearnProgressRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<Row> findAll(UUID workspaceId, UUID membershipId) {
        return jdbc.sql("""
                        select track_slug, lesson_slug, completed_at
                        from learning_lesson_progress
                        where workspace_id = :ws and membership_id = :member
                        order by track_slug, lesson_slug""")
                .param("ws", workspaceId)
                .param("member", membershipId)
                .query((rs, rowNum) -> new Row(
                        rs.getString("track_slug"),
                        rs.getString("lesson_slug"),
                        rs.getTimestamp("completed_at").toInstant()))
                .list();
    }

    /** Returns {@code true} when a new row was inserted, {@code false} if already completed. */
    boolean insertIfAbsent(UUID workspaceId, UUID membershipId, String trackSlug, String lessonSlug, Instant now) {
        int inserted = jdbc.sql("""
                        insert into learning_lesson_progress (workspace_id, membership_id, track_slug, lesson_slug, completed_at)
                        values (:ws, :member, :track, :lesson, :now)
                        on conflict (workspace_id, membership_id, track_slug, lesson_slug) do nothing""")
                .param("ws", workspaceId)
                .param("member", membershipId)
                .param("track", trackSlug)
                .param("lesson", lessonSlug)
                .param("now", Timestamp.from(now))
                .update();
        return inserted == 1;
    }

    Instant completedAt(UUID workspaceId, UUID membershipId, String trackSlug, String lessonSlug) {
        return jdbc.sql("""
                        select completed_at
                        from learning_lesson_progress
                        where workspace_id = :ws and membership_id = :member
                          and track_slug = :track and lesson_slug = :lesson""")
                .param("ws", workspaceId)
                .param("member", membershipId)
                .param("track", trackSlug)
                .param("lesson", lessonSlug)
                .query(Timestamp.class)
                .single()
                .toInstant();
    }

    /** Returns {@code true} when a row was deleted, {@code false} if it did not exist. */
    boolean delete(UUID workspaceId, UUID membershipId, String trackSlug, String lessonSlug) {
        int deleted = jdbc.sql("""
                        delete from learning_lesson_progress
                        where workspace_id = :ws and membership_id = :member
                          and track_slug = :track and lesson_slug = :lesson""")
                .param("ws", workspaceId)
                .param("member", membershipId)
                .param("track", trackSlug)
                .param("lesson", lessonSlug)
                .update();
        return deleted == 1;
    }

    void deleteAllForMember(UUID workspaceId, UUID membershipId) {
        jdbc.sql("""
                        delete from learning_lesson_progress
                        where workspace_id = :ws and membership_id = :member""").param("ws", workspaceId).param("member", membershipId).update();
    }
}
