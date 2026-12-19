package com.returnless.domain;

public enum OrderState {
    PLACED(1),
    CONFIRMED(2),
    SHIPPED(3),
    ATTEMPTED(4),
    DELIVERED(5),
    RTO(5);

    private final int rank;

    OrderState(int rank) {
        this.rank = rank;
    }

    public int rank() {
        return rank;
    }

    public boolean isTerminal() {
        return this == DELIVERED || this == RTO;
    }
}
