package br.com.liberdadefamilia.planning.internal;

import br.com.liberdadefamilia.planning.ReserveSnapshot;
import br.com.liberdadefamilia.planning.ReserveSnapshotProvider;
import br.com.liberdadefamilia.workspace.Role;
import br.com.liberdadefamilia.workspace.WorkspaceMember;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Delegates to {@link ReserveService#view(WorkspaceMember)}, enforcing internal YOUTH isolation. */
@Service
class ReserveSnapshotService implements ReserveSnapshotProvider {

    private final ReserveService reserveService;

    ReserveSnapshotService(ReserveService reserveService) {
        this.reserveService = reserveService;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ReserveSnapshot> snapshot(WorkspaceMember member) {
        if (member.role() == Role.YOUTH) {
            return Optional.empty();
        }
        ReserveView view = reserveService.view(member);
        return Optional.of(new ReserveSnapshot(
                view.balance().amount(),
                view.averageMonthlyCost() == null
                        ? null
                        : view.averageMonthlyCost().amount(),
                view.costSource().name(),
                view.targetMonths(),
                view.balance().currency().getCurrencyCode()));
    }
}
