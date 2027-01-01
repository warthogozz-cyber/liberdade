package br.com.liberdadefamilia.learn.internal;

import br.com.liberdadefamilia.shared.DomainException;

/** Validation rejection for ephemeral simulator requests (never includes typed financial values). */
final class LearnRejectedException extends DomainException {

    private LearnRejectedException(String detail) {
        super(422, "learn.simulation-invalid", detail);
    }

    static LearnRejectedException invalid(String detail) {
        return new LearnRejectedException(detail);
    }
}
