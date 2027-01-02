package br.com.liberdadefamilia.markets;

import java.util.Optional;
import java.util.UUID;

/** Public read-only reference for the family's personal basket inflation, gated by {@code markets} and plan. */
public interface PersonalInflationReference {

    /** Returns the 12-month personal basket variation when {@code markets} and {@code FAMILY} are open. */
    Optional<PersonalInflationSnapshot> latest12m(UUID workspaceId);
}
