/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.components;

/** One retry budget per visit or explicit Play. No Android or wall clock dependency. */
final class StoryStartGuard {
    static final long FIRST_MS = 8_000L;
    static final long FRESH_MS = 14_000L;
    static final long STALL_MS = 4_000L;
    static final long LOADING_MS = 300L;
    static final int WAIT = 0, RETRY = 1, STOP = 2;

    private boolean retried, stopped, attached, moving;
    private long since, position, lastProgress;

    StoryStartGuard(long now) {
        since = now;
    }

    long sourceBudget() {
        return retried ? FRESH_MS : FIRST_MS;
    }

    // A seek is not playout. Start comparing against the new baseline.
    void prepared(long now, long baseline) {
        since = now;
        position = baseline;
        attached = true;
        moving = false;
    }

    void pause(long now) {
        since = now;
        moving = false;
    }

    boolean advancing() { return moving; }

    boolean loading(long now) {
        return !stopped && !moving && now - since >= LOADING_MS;
    }

    int sample(long now, boolean failed, boolean playing, long current) {
        if (stopped) return STOP;
        if (!failed && attached && playing && current > position) {
            position = current;
            lastProgress = since = now;
            moving = true;
            return WAIT;
        }
        if (!playing || now - lastProgress >= LOADING_MS) moving = false;
        if (!failed && now - since < (attached ? STALL_MS : sourceBudget())) return WAIT;
        moving = false;
        if (retried) {
            stopped = true;
            return STOP;
        }
        retried = true;
        attached = false;
        since = now;
        return RETRY;
    }
}
