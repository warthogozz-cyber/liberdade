/**
 * The "Aprender" financial literacy hub: structured learning tracks, per-member lesson progress, educational
 * simulators (ephemeral, pure BigDecimal math), and safe read-only prefill snapshots.
 */
@ApplicationModule(allowedDependencies = {"workspace", "indicators", "planning", "markets", "shared"})
package br.com.liberdadefamilia.learn;

import org.springframework.modulith.ApplicationModule;
