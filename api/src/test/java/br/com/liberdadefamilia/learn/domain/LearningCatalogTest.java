package br.com.liberdadefamilia.learn.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LearningCatalogTest {

    @Test
    void hasFiveTracksWithFiveUniqueValidSlugs() {
        assertThat(LearningCatalog.tracks()).hasSize(5);
        assertThat(LearningCatalog.totalLessons()).isEqualTo(25);
        for (var track : LearningCatalog.tracks()) {
            assertThat(track.slug()).matches("^[a-z0-9-]{1,64}$");
            assertThat(track.lessons()).hasSize(5).doesNotHaveDuplicates();
            track.lessons().forEach(l -> assertThat(l).matches("^[a-z0-9-]{1,64}$"));
        }
        assertThat(LearningCatalog.contains("renda-fixa-basico", "protecao-do-fgc"))
                .isTrue();
        assertThat(LearningCatalog.contains("renda-fixa-basico", "inexistente")).isFalse();
        assertThat(LearningCatalog.findTrack("mesada-e-jovens")).isPresent();
        assertThat(LearningCatalog.findTrack("inexistente")).isEmpty();
    }
}
