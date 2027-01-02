package br.com.liberdadefamilia.learn.internal;

import br.com.liberdadefamilia.shared.DomainException;

/** Not-found exceptions for unknown learning tracks/lessons or unknown simulator kinds. */
final class LearnNotFoundException extends DomainException {

    private LearnNotFoundException(String code, String detail) {
        super(404, code, detail);
    }

    static LearnNotFoundException lesson() {
        return new LearnNotFoundException("learn.not-found", "Lição ou trilha não encontrada.");
    }

    static LearnNotFoundException simulation() {
        return new LearnNotFoundException("learn.simulation-not-found", "Simulador não encontrado.");
    }
}
