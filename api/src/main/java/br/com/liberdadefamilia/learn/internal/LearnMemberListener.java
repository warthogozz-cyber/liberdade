package br.com.liberdadefamilia.learn.internal;

import br.com.liberdadefamilia.workspace.MemberRemoved;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Deletes a member's learning progress in the same transaction that removes their membership. */
@Component
class LearnMemberListener {

    private final LearnProgressRepository repository;

    LearnMemberListener(LearnProgressRepository repository) {
        this.repository = repository;
    }

    @EventListener
    void on(MemberRemoved event) {
        repository.deleteAllForMember(event.workspaceId(), event.membershipId());
    }
}
