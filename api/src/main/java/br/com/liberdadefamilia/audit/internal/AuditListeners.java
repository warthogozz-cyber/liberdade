package br.com.liberdadefamilia.audit.internal;

import br.com.liberdadefamilia.audit.AuditEntry;
import br.com.liberdadefamilia.audit.AuditTrail;
import br.com.liberdadefamilia.billing.CheckoutStarted;
import br.com.liberdadefamilia.billing.PlanActivated;
import br.com.liberdadefamilia.billing.PlanEnded;
import br.com.liberdadefamilia.billing.RefundRequested;
import br.com.liberdadefamilia.builder.BuilderBoardDeleted;
import br.com.liberdadefamilia.identity.PasskeyRemoved;
import br.com.liberdadefamilia.identity.SignedIn;
import br.com.liberdadefamilia.ledger.StatementImported;
import br.com.liberdadefamilia.markets.MarketAdded;
import br.com.liberdadefamilia.markets.MarketEdited;
import br.com.liberdadefamilia.markets.MarketHomeCleared;
import br.com.liberdadefamilia.markets.MarketHomeSet;
import br.com.liberdadefamilia.markets.PriceRecorded;
import br.com.liberdadefamilia.markets.ProductsMerged;
import br.com.liberdadefamilia.markets.ReceiptAdded;
import br.com.liberdadefamilia.planning.GoalArchived;
import br.com.liberdadefamilia.planning.RecurringRuleArchived;
import br.com.liberdadefamilia.planning.RecurringRuleCreated;
import br.com.liberdadefamilia.planning.RecurringRuleEdited;
import br.com.liberdadefamilia.planning.ReserveCostChanged;
import br.com.liberdadefamilia.planning.ReserveTargetChanged;
import br.com.liberdadefamilia.ventures.VentureClosed;
import br.com.liberdadefamilia.ventures.VentureDeleted;
import br.com.liberdadefamilia.workspace.InvitationCreated;
import br.com.liberdadefamilia.workspace.InvitationKind;
import br.com.liberdadefamilia.workspace.InvitationRevoked;
import br.com.liberdadefamilia.workspace.MemberJoined;
import br.com.liberdadefamilia.workspace.MemberRemoved;
import br.com.liberdadefamilia.workspace.MemberRoleChanged;
import br.com.liberdadefamilia.workspace.ModuleToggled;
import br.com.liberdadefamilia.workspace.RecoveryCreated;
import br.com.liberdadefamilia.workspace.RecoveryUsed;
import br.com.liberdadefamilia.workspace.WorkspaceDeletionCancelled;
import br.com.liberdadefamilia.workspace.WorkspaceDeletionRequested;
import br.com.liberdadefamilia.workspace.WorkspaceRenamed;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * One plain, synchronous listener per event. They join the publisher's transaction, so an action that fails takes its
 * audit row with it; {@code SignedIn} is published after commit and its row simply commits on its own. Metadata holds
 * fixed labels and ids only: no names, no addresses. A product join targets {@code PRODUCT}, the one that stayed; the
 * shopping list itself is day-to-day and has no audit.
 */
@Component
class AuditListeners {

    private final AuditTrail trail;

    AuditListeners(AuditTrail trail) {
        this.trail = trail;
    }

    @EventListener
    void on(SignedIn event) {
        record(
                null,
                event.userId(),
                "auth.signed_in",
                "USER",
                event.userId(),
                Map.of(
                        "method", event.method().name(),
                        "browser", event.device().browser(),
                        "os", event.device().os()));
    }

    @EventListener
    void on(PasskeyRemoved event) {
        record(null, event.userId(), "passkey.removed", "USER", event.userId(), Map.of());
    }

    @EventListener
    void on(MemberJoined event) {
        record(
                event.workspaceId(),
                event.userId(),
                "member.joined",
                "MEMBERSHIP",
                event.membershipId(),
                Map.of("role", event.role().name()));
    }

    @EventListener
    void on(MemberRoleChanged event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "member.role_changed",
                "MEMBERSHIP",
                event.membershipId(),
                Map.of("from", event.from().name(), "to", event.to().name()));
    }

    @EventListener
    void on(MemberRemoved event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "member.removed",
                "MEMBERSHIP",
                event.membershipId(),
                Map.of("reason", event.reason().name()));
    }

    @EventListener
    void on(RecurringRuleCreated event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "recurring_rule.created",
                "RECURRING_RULE",
                event.ruleId(),
                Map.of());
    }

    @EventListener
    void on(RecurringRuleEdited event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "recurring_rule.edited",
                "RECURRING_RULE",
                event.ruleId(),
                Map.of());
    }

    @EventListener
    void on(RecurringRuleArchived event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "recurring_rule.archived",
                "RECURRING_RULE",
                event.ruleId(),
                Map.of());
    }

    @EventListener
    void on(GoalArchived event) {
        record(event.workspaceId(), event.actorUserId(), "goal.archived", "GOAL", event.goalId(), Map.of());
    }

    @EventListener
    void on(VentureClosed event) {
        record(event.workspaceId(), event.actorUserId(), "venture.closed", "VENTURE", event.ventureId(), Map.of());
    }

    @EventListener
    void on(VentureDeleted event) {
        record(event.workspaceId(), event.actorUserId(), "venture.deleted", "VENTURE", event.ventureId(), Map.of());
    }

    @EventListener
    void on(BuilderBoardDeleted event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "builder.board_deleted",
                "BOARD",
                event.boardId(),
                Map.of());
    }

    @EventListener
    void on(MarketAdded event) {
        record(event.workspaceId(), event.actorUserId(), "market.added", "MARKET", event.marketId(), Map.of());
    }

    @EventListener
    void on(MarketEdited event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "market.edited",
                "MARKET",
                event.marketId(),
                Map.of("change", event.change().name()));
    }

    @EventListener
    void on(ReceiptAdded event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "receipt.added",
                "RECEIPT",
                event.receiptId(),
                Map.of("mode", event.mode(), "itemCount", String.valueOf(event.itemCount())));
    }

    @EventListener
    void on(PriceRecorded event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "price.recorded",
                "MARKET",
                event.marketId(),
                Map.of("source", "QUICK"));
    }

    @EventListener
    void on(ProductsMerged event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "products.merged",
                "PRODUCT",
                event.keptProductId(),
                Map.of("removedProductId", event.removedProductId().toString()));
    }

    @EventListener
    void on(MarketHomeSet event) {
        record(event.workspaceId(), event.actorUserId(), "market_home.set", "WORKSPACE", event.workspaceId(), Map.of());
    }

    @EventListener
    void on(MarketHomeCleared event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "market_home.cleared",
                "WORKSPACE",
                event.workspaceId(),
                Map.of());
    }

    @EventListener
    void on(ReserveTargetChanged event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "reserve.target_changed",
                "WORKSPACE",
                event.workspaceId(),
                Map.of());
    }

    @EventListener
    void on(ReserveCostChanged event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "reserve.cost_changed",
                "WORKSPACE",
                event.workspaceId(),
                Map.of());
    }

    @EventListener
    void on(WorkspaceRenamed event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "workspace.renamed",
                "WORKSPACE",
                event.workspaceId(),
                Map.of());
    }

    @EventListener
    void on(WorkspaceDeletionRequested event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "workspace.deletion_requested",
                "WORKSPACE",
                event.workspaceId(),
                Map.of());
    }

    @EventListener
    void on(WorkspaceDeletionCancelled event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "workspace.deletion_cancelled",
                "WORKSPACE",
                event.workspaceId(),
                Map.of());
    }

    @EventListener
    void on(InvitationCreated event) {
        if (event.kind() != InvitationKind.INVITE) {
            return;
        }
        record(
                event.workspaceId(),
                event.actorUserId(),
                "invitation.created",
                "INVITATION",
                event.invitationId(),
                Map.of("role", event.role().name()));
    }

    @EventListener
    void on(InvitationRevoked event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "invitation.revoked",
                "INVITATION",
                event.invitationId(),
                Map.of());
    }

    @EventListener
    void on(RecoveryCreated event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "recovery.created",
                "MEMBERSHIP",
                event.targetMembershipId(),
                Map.of());
    }

    @EventListener
    void on(RecoveryUsed event) {
        record(
                event.workspaceId(),
                event.userId(),
                "recovery.used",
                "MEMBERSHIP",
                event.targetMembershipId(),
                Map.of());
    }

    @EventListener
    void on(ModuleToggled event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "module.toggled",
                "MODULE",
                null,
                Map.of("key", event.key().wire(), "enabled", String.valueOf(event.enabled())));
    }

    /** Only the Founder offer is on sale, so the product is a fixed label; billing's internals stay its own. */
    @EventListener
    void on(CheckoutStarted event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "billing.checkout-started",
                "ORDER",
                event.orderId(),
                Map.of("product", "FOUNDER_2026"));
    }

    @EventListener
    void on(PlanActivated event) {
        record(event.workspaceId(), null, "plan.activated", "PLAN", event.workspaceId(), Map.of());
    }

    @EventListener
    void on(RefundRequested event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "billing.refund-requested",
                "ORDER",
                event.orderId(),
                Map.of("reason", event.reason().name()));
    }

    @EventListener
    void on(PlanEnded event) {
        record(event.workspaceId(), null, "plan.ended", "PLAN", event.workspaceId(), Map.of("reason", event.reason()));
    }

    /** The counts of an import, never what was in the lines. */
    @EventListener
    void on(StatementImported event) {
        record(
                event.workspaceId(),
                event.actorUserId(),
                "transactions.imported",
                "ACCOUNT",
                event.accountId(),
                Map.of(
                        "created",
                        String.valueOf(event.created()),
                        "confirmed",
                        String.valueOf(event.confirmed()),
                        "skipped",
                        String.valueOf(event.skipped())));
    }

    private void record(
            @Nullable UUID workspaceId,
            @Nullable UUID actorUserId,
            String action,
            String targetType,
            @Nullable UUID targetId,
            Map<String, String> metadata) {
        trail.record(new AuditEntry(workspaceId, actorUserId, action, targetType, targetId, metadata));
    }
}
