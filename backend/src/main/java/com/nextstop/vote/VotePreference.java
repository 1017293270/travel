package com.nextstop.vote;

public enum VotePreference {
    WANT,
    MAYBE,
    NO;

    public boolean positive() {
        return this != NO;
    }
}
