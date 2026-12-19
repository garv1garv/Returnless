package com.returnless.domain;

import java.time.Instant;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Deterministic order lifecycle state machine:
 * placed -> confirmed -> shipped -> attempted -> delivered | rto
 * with an optional NDR sub-state while in ATTEMPTED.
 *
 * Out-of-order courier events are handled using sequence number / event timestamp:
 * - Forward progress to a higher-rank state is accepted (monotonic convergence).
 * - Regressions from a higher-rank or terminal state are rejected.
 */
public class OrderStateMachine {

    private static final Map<OrderState, Set<OrderState>> ALLOWED = new EnumMap<>(OrderState.class);

    static {
        ALLOWED.put(OrderState.PLACED, EnumSet.of(OrderState.CONFIRMED, OrderState.SHIPPED, OrderState.ATTEMPTED, OrderState.DELIVERED, OrderState.RTO));
        ALLOWED.put(OrderState.CONFIRMED, EnumSet.of(OrderState.SHIPPED, OrderState.ATTEMPTED, OrderState.DELIVERED, OrderState.RTO));
        ALLOWED.put(OrderState.SHIPPED, EnumSet.of(OrderState.ATTEMPTED, OrderState.DELIVERED, OrderState.RTO));
        ALLOWED.put(OrderState.ATTEMPTED, EnumSet.of(OrderState.ATTEMPTED, OrderState.DELIVERED, OrderState.RTO));
        ALLOWED.put(OrderState.DELIVERED, EnumSet.noneOf(OrderState.class));
        ALLOWED.put(OrderState.RTO, EnumSet.noneOf(OrderState.class));
    }

    public record TransitionResult(boolean applied, OrderState newState, String ndrSubState, String reason) {}

    public TransitionResult apply(OrderState currentState,
                                  long currentSeq,
                                  Instant currentEventAt,
                                  String currentNdrSubState,
                                  OrderState targetState,
                                  long incomingSeq,
                                  Instant incomingEventAt,
                                  String incomingNdrSubState) {
        if (currentState == targetState && targetState != OrderState.ATTEMPTED) {
            return new TransitionResult(false, currentState, currentNdrSubState, "Already in state " + currentState);
        }

        if (currentState.isTerminal()) {
            return new TransitionResult(false, currentState, currentNdrSubState, "Terminal state " + currentState + " ignores " + targetState);
        }

        // If target has strictly lower rank, it's an out-of-order stale event -> reject regression.
        if (targetState.rank() < currentState.rank()) {
            return new TransitionResult(false, currentState, currentNdrSubState, "Out-of-order regression ignored: " + currentState + " -> " + targetState);
        }

        if (!ALLOWED.getOrDefault(currentState, Set.of()).contains(targetState)) {
            return new TransitionResult(false, currentState, currentNdrSubState, "Invalid transition: " + currentState + " -> " + targetState);
        }

        // For repeated ATTEMPTED updates (e.g. NDR sub-state), require newer seq or timestamp.
        if (currentState == OrderState.ATTEMPTED && targetState == OrderState.ATTEMPTED) {
            boolean newerSeq = incomingSeq > currentSeq;
            boolean newerTs = currentEventAt == null || (incomingEventAt != null && !incomingEventAt.isBefore(currentEventAt));
            if (!newerSeq && !newerTs) {
                return new TransitionResult(false, currentState, currentNdrSubState, "Stale ATTEMPTED/NDR event ignored");
            }
            String sub = incomingNdrSubState != null ? incomingNdrSubState : currentNdrSubState;
            return new TransitionResult(true, OrderState.ATTEMPTED, sub, "NDR sub-state updated");
        }

        String nextNdr = (targetState == OrderState.ATTEMPTED) ? incomingNdrSubState : null;
        return new TransitionResult(true, targetState, nextNdr, "Transitioned " + currentState + " -> " + targetState);
    }
}
