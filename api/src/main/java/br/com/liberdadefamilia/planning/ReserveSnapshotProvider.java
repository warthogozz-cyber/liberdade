package br.com.liberdadefamilia.planning;

import br.com.liberdadefamilia.workspace.WorkspaceMember;
import java.util.Optional;

/** Public read-only access to the family's emergency reserve snapshot, never returned for {@code YOUTH}. */
public interface ReserveSnapshotProvider {

    /** Returns the family's reserve snapshot, or empty if the caller is {@code Role.YOUTH}. */
    Optional<ReserveSnapshot> snapshot(WorkspaceMember member);
}
