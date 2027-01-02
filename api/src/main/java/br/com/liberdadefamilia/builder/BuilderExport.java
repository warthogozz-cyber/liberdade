package br.com.liberdadefamilia.builder;

import java.util.List;
import java.util.UUID;

/** Read-only export contract consumed by {@code privacy} regardless of whether {@code builder} is enabled. */
public interface BuilderExport {

    /** Every board of the family (active and archived). */
    List<ExportedBoard> boards(UUID workspaceId);

    /** Boards of the family created by this membership (active and archived). */
    List<ExportedBoard> boardsCreatedBy(UUID workspaceId, UUID membershipId);
}
