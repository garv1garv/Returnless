package com.returnless;

import com.returnless.domain.OrderState;
import com.returnless.domain.OrderStateMachine;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OrderStateMachineTest {

    private final OrderStateMachine sm = new OrderStateMachine();

    @Test
    void shuffledCourierEventsConvergeToCorrectFinalState() {
        Instant t0 = Instant.parse("2026-12-01T10:00:00Z");
        record Event(OrderState state, long seq, Instant at, String ndr) {}

        List<Event> shuffled = List.of(
            new Event(OrderState.DELIVERED, 4, t0.plusSeconds(300), null),
            new Event(OrderState.SHIPPED, 2, t0.plusSeconds(100), null),
            new Event(OrderState.ATTEMPTED, 3, t0.plusSeconds(200), "CUSTOMER_UNAVAILABLE"),
            new Event(OrderState.CONFIRMED, 1, t0.plusSeconds(50), null)
        );

        OrderState current = OrderState.PLACED;
        long currentSeq = 0;
        Instant currentAt = t0;
        String currentNdr = null;

        for (Event e : shuffled) {
            var res = sm.apply(current, currentSeq, currentAt, currentNdr, e.state(), e.seq(), e.at(), e.ndr());
            if (res.applied()) {
                current = res.newState();
                currentSeq = e.seq();
                currentAt = e.at();
                currentNdr = res.ndrSubState();
            }
        }

        assertThat(current).isEqualTo(OrderState.DELIVERED);
        assertThat(currentNdr).isNull();
    }

    @Test
    void terminalStateRejectsRegressions() {
        Instant t0 = Instant.parse("2026-12-01T10:00:00Z");
        var res = sm.apply(OrderState.RTO, 5, t0, null, OrderState.SHIPPED, 2, t0.minusSeconds(100), null);
        assertThat(res.applied()).isFalse();
        assertThat(res.newState()).isEqualTo(OrderState.RTO);
    }

    @Test
    void ndrSubStateUpdatesOnNewerAttempt() {
        Instant t0 = Instant.parse("2026-12-01T10:00:00Z");
        var res = sm.apply(OrderState.ATTEMPTED, 3, t0, "ADDRESS_INCOMPLETE", OrderState.ATTEMPTED, 4, t0.plusSeconds(60), "RESCHEDULE_REQUESTED");
        assertThat(res.applied()).isTrue();
        assertThat(res.ndrSubState()).isEqualTo("RESCHEDULE_REQUESTED");
    }
}
