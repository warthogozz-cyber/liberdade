/**
 * What people agreed to and who agreed for them: the parental consent a guardian gives for a YOUTH member, and the
 * guardian's way to take it back.
 */
@ApplicationModule(
        allowedDependencies = {
            "identity",
            "workspace",
            "ledger",
            "billing",
            "audit",
            "planning",
            "gamification",
            "ventures",
            "markets",
            "learn",
            "builder",
            "shared"
        })
package br.com.liberdadefamilia.privacy;

import org.springframework.modulith.ApplicationModule;
