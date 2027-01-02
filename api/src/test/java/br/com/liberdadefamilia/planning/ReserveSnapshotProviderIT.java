package br.com.liberdadefamilia.planning;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.support.TestClock;
import br.com.liberdadefamilia.support.TestLedger;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import br.com.liberdadefamilia.workspace.Memberships;
import br.com.liberdadefamilia.workspace.Role;
import br.com.liberdadefamilia.workspace.WorkspaceMember;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Read-only emergency reserve snapshots exposed by planning, with internal YOUTH isolation. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ReserveSnapshotProviderIT.Config.class})
class ReserveSnapshotProviderIT {

    @TestConfiguration(proxyBeanMethods = false)
    static class Config {

        @Bean
        @Primary
        TestClock testClock() {
            return new TestClock();
        }
    }

    @Autowired
    ReserveSnapshotProvider provider;

    @Autowired
    Memberships memberships;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestUsers users;

    @Autowired
    TestWorkspaces workspaces;

    @Autowired
    TestLedger ledger;

    @Autowired
    TestClock clock;

    private UUID ws;
    private UUID ownerMembership;
    private UUID adultMembership;
    private UUID viewerMembership;
    private UUID youthMembership;

    @BeforeEach
    void family() {
        clock.freeze(Instant.parse("2026-11-20T12:00:00Z"));
        UUID ana = users.create("Ana Teste", "ana@example.com");
        UUID bia = users.create("Bia Teste", "bia@example.com");
        UUID vera = users.create("Vera Teste", "vera@example.com");
        UUID leo = users.create("Leo Teste", "leo@example.com");
        ws = workspaces.createFor(ana);
        ownerMembership = workspaces.membershipOf(ws, ana);
        adultMembership = workspaces.addMember(ws, bia, Role.ADULT);
        viewerMembership = workspaces.addMember(ws, vera, Role.VIEWER);
        youthMembership = workspaces.addMember(ws, leo, Role.YOUTH);
    }

    @AfterEach
    void restoreClock() {
        clock.release();
    }

    @Test
    void adultsAndViewerGetReserveSnapshot() {
        reserveAccount("12000.00");

        // NONE cost source initially (no history, no manual cost)
        for (UUID membershipId : new UUID[] {ownerMembership, adultMembership, viewerMembership}) {
            WorkspaceMember member = memberships.activeMember(ws, membershipId).orElseThrow();
            assertThat(provider.snapshot(member)).hasValueSatisfying(snap -> {
                assertThat(snap.balance()).isEqualByComparingTo("12000.00");
                assertThat(snap.averageMonthlyCost()).isNull();
                assertThat(snap.costSource()).isEqualTo("NONE");
                assertThat(snap.targetMonths()).isEqualTo(6);
                assertThat(snap.currency()).isEqualTo("BRL");
            });
        }

        // Now add history across 3 full months before 2026-11 (2026-08, 2026-09, 2026-10)
        UUID cat = ledger.categoryOf(ws, "EXPENSE", "Mercado");
        ledger.expense(ws, ownerMembership, cat, "100.00", LocalDate.of(2026, 7, 10));
        ledger.expense(ws, ownerMembership, cat, "3000.00", LocalDate.of(2026, 8, 10));
        ledger.expense(ws, ownerMembership, cat, "4500.00", LocalDate.of(2026, 9, 10));
        ledger.expense(ws, ownerMembership, cat, "6000.00", LocalDate.of(2026, 10, 10));

        WorkspaceMember owner = memberships.activeMember(ws, ownerMembership).orElseThrow();
        assertThat(provider.snapshot(owner)).hasValueSatisfying(snap -> {
            assertThat(snap.balance()).isEqualByComparingTo("12000.00");
            assertThat(snap.averageMonthlyCost()).isEqualByComparingTo("4500.00");
            assertThat(snap.costSource()).isEqualTo("HISTORY");
            assertThat(snap.targetMonths()).isEqualTo(6);
            assertThat(snap.currency()).isEqualTo("BRL");
        });
    }

    @Test
    void youthGetsEmptySnapshot() {
        reserveAccount("15000.00");
        UUID cat = ledger.categoryOf(ws, "EXPENSE", "Mercado");
        ledger.expense(ws, ownerMembership, cat, "100.00", LocalDate.of(2026, 7, 10));
        ledger.expense(ws, ownerMembership, cat, "3000.00", LocalDate.of(2026, 8, 10));
        ledger.expense(ws, ownerMembership, cat, "3000.00", LocalDate.of(2026, 9, 10));
        ledger.expense(ws, ownerMembership, cat, "3000.00", LocalDate.of(2026, 10, 10));

        WorkspaceMember youth = memberships.activeMember(ws, youthMembership).orElseThrow();
        assertThat(provider.snapshot(youth)).isEmpty();
    }

    private void reserveAccount(String initialBalance) {
        jdbc.sql("""
                        insert into accounts (workspace_id, name, type, currency, initial_balance, is_reserve)
                        values (:ws, 'Reserva', 'SAVINGS', 'BRL', :balance::numeric, true)""").param("ws", ws).param("balance", initialBalance).update();
    }
}
