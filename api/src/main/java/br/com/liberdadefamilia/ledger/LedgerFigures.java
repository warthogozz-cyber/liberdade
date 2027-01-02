package br.com.liberdadefamilia.ledger;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The ledger figures the planning module reads. Every method looks only at the given family. Sums count confirmed,
 * not deleted transactions, unless the method says otherwise. Periods include both ends.
 */
public interface LedgerFigures {

    /** The family's category, archived or not; empty when the family has no such category. */
    Optional<CategoryRef> category(UUID workspaceId, UUID categoryId);

    /** One row for each category with confirmed spending from {@code from} to {@code to}, with its parent. */
    List<CategorySpending> confirmedExpenseByCategory(UUID workspaceId, LocalDate from, LocalDate to);

    /** Total confirmed, not deleted income from {@code from} to {@code to}; zero when none exists. */
    BigDecimal confirmedIncomeTotal(UUID workspaceId, LocalDate from, LocalDate to);

    /** The family's account, archived or not; empty when the family has no such account. */
    Optional<AccountRef> account(UUID workspaceId, UUID accountId);

    /** The balance the accounts screen shows for the account; zero when the family has no such account. */
    BigDecimal accountBalance(UUID workspaceId, UUID accountId);

    /** The balance of the accounts that are not archived, counting transactions dated up to {@code day}. */
    BigDecimal activeBalanceOn(UUID workspaceId, LocalDate day);

    /** The balance of the reserve accounts that are not archived, counting transactions dated up to {@code day}. */
    BigDecimal reserveBalanceOn(UUID workspaceId, LocalDate day);

    /** Whether any account that is not archived is marked as part of the reserve. */
    boolean hasReserveAccounts(UUID workspaceId);

    /**
     * The confirmed spending of each month from {@code from} to {@code to} that has any, oldest first. Transfers never
     * count. With {@code withoutRuleOnly}, only the spending that came from no recurring rule.
     */
    List<MonthTotal> confirmedExpenseByMonth(UUID workspaceId, YearMonth from, YearMonth to, boolean withoutRuleOnly);

    /** The date of the family's first confirmed transaction of any kind; empty when it has none. */
    Optional<LocalDate> firstConfirmedOn(UUID workspaceId);

    /** The confirmed spending from {@code from} to {@code to}, split into fixed and variable. */
    SpendingSplit fixedAndVariable(UUID workspaceId, LocalDate from, LocalDate to);

    /**
     * The money still to come: the open planned transactions dated up to {@code until}, overdue ones included, and the
     * confirmed ones dated after {@code today} and up to {@code until}. By date. Each comes as what it does to the
     * accounts that are not archived, the same ones {@link #activeBalanceOn} counts: an income or expense on an
     * archived account is left out; a transfer between two counted accounts nets to zero and is left out; a transfer
     * with one archived end comes as an {@code INCOME} into, or an {@code EXPENSE} out of, its counted end. So the kind
     * is never {@code TRANSFER}.
     */
    List<ScheduledFlow> openFlowsAfter(UUID workspaceId, LocalDate today, LocalDate until);

    /**
     * One row for each month, by the month of {@code occurred_on}, with a confirmed, not deleted income or expense
     * marked with the venture, oldest first. Months without such a transaction are absent.
     */
    List<VentureMonth> ventureMonths(UUID workspaceId, UUID ventureId);

    /**
     * Same as {@link #ventureMonths}, keeping only transactions dated on or before {@code until} so a bounded season
     * cuts off strictly at its end day.
     */
    List<VentureMonth> ventureMonthsUntil(UUID workspaceId, UUID ventureId, LocalDate until);

    /**
     * Confirmed, not deleted product sales grouped by month and {@code venture_product_id}. When {@code until} is
     * non-null, only transactions dated on or before it count.
     */
    List<VentureProductSale> ventureProductSales(UUID workspaceId, UUID ventureId, @Nullable LocalDate until);

    /** Count of not-deleted transactions per {@code venture_product_id} for the venture. */
    Map<UUID, Integer> ventureSaleCounts(UUID workspaceId, UUID ventureId);

    /**
     * Confirmed, not deleted income and expense transactions of the venture dated on or before {@code until}, ordered
     * by {@code (occurred_on, created_at, id)} for chronological season payback calculation.
     */
    List<VentureFlow> ventureFlowsUntil(UUID workspaceId, UUID ventureId, LocalDate until);

    /** Every date the rule already has an occurrence for, skipped (deleted) ones included. */
    Set<LocalDate> occupiedDates(UUID workspaceId, UUID ruleId);
}
