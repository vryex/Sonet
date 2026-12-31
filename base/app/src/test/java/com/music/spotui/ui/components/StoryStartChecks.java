/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.components;

import static com.music.spotui.ui.components.StoryStartGuard.*;

/** Deterministic checks. Can also run directly with a JDK, without Android. */
public final class StoryStartChecks {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    public static void main(String[] args) {
        StoryStartGuard g = new StoryStartGuard(100);
        check(g.sourceBudget() == 8000);
        check(!g.loading(399) && g.loading(400));
        check(g.sample(8099, false, false, 0) == WAIT);
        check(g.sample(8100, false, false, 0) == RETRY);
        check(g.sourceBudget() == 14000);
        check(g.sample(22099, false, false, 0) == WAIT);
        check(g.sample(22100, false, false, 0) == STOP);
        check(g.sample(22101, false, true, 20) == STOP);
        check(!g.loading(22101));

        g = new StoryStartGuard(0);
        g.prepared(7999, 0);
        check(g.sample(11998, false, true, 0) == WAIT);
        check(g.sample(11999, false, true, 0) == RETRY);
        g.prepared(25998, 0);
        check(g.sample(29997, false, false, 0) == WAIT);
        check(g.sample(29998, false, false, 0) == STOP);

        g = new StoryStartGuard(0);
        check(g.sample(1, true, false, 0) == RETRY);
        check(g.sample(2, true, false, 0) == STOP);

        g = new StoryStartGuard(0);
        g.prepared(0, 0);
        for (long t = 50; t <= 60000; t += 50) {
            check(g.sample(t, false, true, t) == WAIT);
            check(g.advancing() && !g.loading(t));
        }
        check(g.sample(60300, false, true, 60000) == WAIT && !g.advancing());
        check(g.sample(64000, false, true, 60000) == RETRY);
        g.prepared(67000, 60000);
        check(g.sample(67050, false, true, 60050) == WAIT && g.advancing());
        check(g.sample(71050, false, false, 60050) == STOP);

        g = new StoryStartGuard(0);
        g.prepared(100, 5000);
        check(g.sample(200, false, true, 5000) == WAIT && !g.advancing());
        check(g.sample(250, false, true, 5050) == WAIT && g.advancing());
        g.pause(300);
        check(!g.advancing());
        g.pause(120300); // resume: do not charge two minutes in background
        check(g.sample(120350, false, false, 5050) == WAIT);
        g.prepared(120500, 0); // moved selection
        check(g.sample(120550, false, true, 50) == WAIT && g.advancing());
        check(g.sample(120600, true, false, 50) == RETRY);
        check(g.sample(134600, false, false, 50) == STOP);
        System.out.println("StoryStartChecks OK");
    }
}
