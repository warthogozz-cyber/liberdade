package br.com.liberdadefamilia.learn.internal;

import br.com.liberdadefamilia.learn.ExportedLessonProgress;
import br.com.liberdadefamilia.learn.LearnExport;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Reads personal learning progress for data export without checking whether {@code learn} is enabled. */
@Component
class LearnJdbcExport implements LearnExport {

    private final JdbcClient jdbc;

    LearnJdbcExport(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<ExportedLessonProgress> of(UUID workspaceId, UUID membershipId) {
        return jdbc.sql("""
                        select track_slug, lesson_slug, completed_at
                        from learning_lesson_progress
                        where workspace_id = :workspaceId and membership_id = :membershipId
                        order by completed_at, track_slug, lesson_slug""")
                .param("workspaceId", workspaceId)
                .param("membershipId", membershipId)
                .query((rs, row) -> new ExportedLessonProgress(
                        rs.getString("track_slug"),
                        rs.getString("lesson_slug"),
                        rs.getTimestamp("completed_at").toInstant()))
                .list();
    }
}
