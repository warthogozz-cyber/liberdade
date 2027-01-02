package br.com.liberdadefamilia.builder.internal;

import br.com.liberdadefamilia.shared.DomainException;

/** The family is on the Grátis plan with billing enabled and already has 2 active Construtor boards (D5). */
final class BuilderLimitReachedException extends DomainException {

    BuilderLimitReachedException() {
        super(
                403,
                "builder.limit-reached",
                "No plano Grátis, a família tem até 2 quadros ativos. Arquive um quadro ou veja o plano Família em"
                        + " Mais > Plano.");
    }
}
