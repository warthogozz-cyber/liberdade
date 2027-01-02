package br.com.liberdadefamilia.learn.domain;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Canonical catalog of learning tracks and lesson slugs (5 tracks x 5 lessons). */
public final class LearningCatalog {

    public record Track(String slug, List<String> lessons) {}

    private static final List<Track> TRACKS = List.of(
            new Track(
                    "organizar-o-mes",
                    List.of(
                            "olhar-entradas-e-saidas",
                            "separar-fixos-e-variaveis",
                            "definir-limites-simples",
                            "prever-contas-do-ano",
                            "revisao-de-10-minutos")),
            new Track(
                    "reserva-de-emergencia",
                    List.of(
                            "para-que-serve",
                            "calcular-custo-essencial",
                            "definir-meta-de-meses",
                            "onde-guardar-conceitos",
                            "separar-e-manter")),
            new Track(
                    "economizar-na-feira",
                    List.of(
                            "lista-antes-de-sair",
                            "preco-por-unidade",
                            "trocas-e-sazonalidade",
                            "comparar-sem-pressa",
                            "acompanhar-sua-inflacao")),
            new Track(
                    "renda-fixa-basico",
                    List.of(
                            "o-que-e-emprestar-dinheiro",
                            "prefixado-selic-cdi-ipca",
                            "liquidez-e-prazo",
                            "imposto-regressivo-e-taxas",
                            "protecao-do-fgc")),
            new Track(
                    "mesada-e-jovens",
                    List.of(
                            "combinar-a-mesada",
                            "querer-vs-precisar",
                            "anotar-no-seu-ritmo",
                            "objetivo-pequeno",
                            "primeira-conversa-sobre-juros")));

    private static final Map<String, Track> BY_SLUG =
            TRACKS.stream().collect(Collectors.toUnmodifiableMap(Track::slug, Function.identity()));

    private static final Map<String, Set<String>> LESSONS_BY_TRACK =
            TRACKS.stream().collect(Collectors.toUnmodifiableMap(Track::slug, t -> Set.copyOf(t.lessons())));

    private static final int TOTAL_LESSONS =
            TRACKS.stream().mapToInt(t -> t.lessons().size()).sum();

    private LearningCatalog() {}

    public static List<Track> tracks() {
        return TRACKS;
    }

    public static int totalLessons() {
        return TOTAL_LESSONS;
    }

    public static Optional<Track> findTrack(String trackSlug) {
        return Optional.ofNullable(BY_SLUG.get(trackSlug));
    }

    public static boolean contains(String trackSlug, String lessonSlug) {
        Set<String> lessons = LESSONS_BY_TRACK.get(trackSlug);
        return lessons != null && lessons.contains(lessonSlug);
    }
}
