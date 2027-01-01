package br.com.liberdadefamilia.ventures.internal;

import br.com.liberdadefamilia.ventures.domain.RecipePer;
import java.math.BigDecimal;

/** A recipe line of a template product pointing at an index in {@link Template#supplies()}. */
public record TemplateRecipeLine(int supplyIndex, BigDecimal quantity, RecipePer per) {}
