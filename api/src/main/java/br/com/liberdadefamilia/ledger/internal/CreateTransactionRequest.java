package br.com.liberdadefamilia.ledger.internal;

import br.com.liberdadefamilia.ledger.TransactionKind;
import br.com.liberdadefamilia.shared.Money;
import br.com.liberdadefamilia.shared.PaymentMethod;
import br.com.liberdadefamilia.shared.TextPatterns;
import br.com.liberdadefamilia.shared.TransactionAmount;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A new transaction as the device sends it. A transfer has {@code toAccountId} and no {@code categoryId}; income and
 * expenses have a category and no destination, which the family rules check. The description is stripped, and a blank
 * one becomes null, before validation. It may hold any character but U+0000, which PostgreSQL text cannot store.
 * {@code memberId} is who the spending was for; null means whoever records it. {@code paymentMethod} is how it was
 * paid, and a transfer has none. {@code tags} are names: the family's tags with those names are used, and the missing
 * ones are made. {@code ventureId} marks an income or an expense as part of one of the family's ventures; the database
 * checks that the venture is the family's.
 */
record CreateTransactionRequest(
        @NotNull UUID id,
        @NotNull TransactionKind kind,
        @NotNull @TransactionAmount Money amount,
        @NotNull LocalDate occurredOn,
        @NotNull UUID accountId,
        @Nullable @Schema(nullable = true) UUID toAccountId,
        @Nullable @Schema(nullable = true) UUID categoryId,
        @Nullable @Schema(nullable = true) UUID memberId,

        @Nullable
        @Schema(nullable = true)
        @Size(max = CreateTransactionRequest.MAX_DESCRIPTION_LENGTH)
        @Pattern(regexp = TextPatterns.WITHOUT_NUL)
        String description,

        @Nullable @Schema(nullable = true) PaymentMethod paymentMethod,
        @Nullable @Schema(nullable = true) @TagNames List<String> tags,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        UUID ventureId,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        UUID ventureProductId,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Integer quantity) {

    static final int MAX_DESCRIPTION_LENGTH = 140;

    CreateTransactionRequest {
        description = cleanDescription(description);
    }

    /** The description stripped, or null when nothing is left. */
    static @Nullable String cleanDescription(@Nullable String description) {
        if (description == null) {
            return null;
        }
        String stripped = description.strip();
        return stripped.isEmpty() ? null : stripped;
    }
}
