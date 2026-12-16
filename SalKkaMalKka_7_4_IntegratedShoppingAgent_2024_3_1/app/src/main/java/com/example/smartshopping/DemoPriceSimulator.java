package com.example.smartshopping;

import java.util.Random;

/**
 * SIMULATION ONLY. Generates plausible price changes without fetching live shopping prices.
 * Original product names and reference prices are separately attributed to government datasets.
 */
public final class DemoPriceSimulator {
    private DemoPriceSimulator() {}

    static int unit(int amount) {
        return amount >= 2000 ? 10 : 1;
    }

    static int snap(int value, int step) {
        return Math.max(step, ((value + step / 2) / step) * step);
    }

    /** One step moves by ~0.5-3.0%; prices remain within 70-130% of the reference value. */
    public static int nextPrice(int reference, int current, Random random) {
        if (reference <= 0 || current <= 0) throw new IllegalArgumentException("positive prices required");
        int u = unit(reference);
        int min = Math.max(u, snap((int)Math.round(reference * .70), u));
        int max = Math.max(min, snap((int)Math.round(reference * 1.30), u));
        int delta = Math.max(u, snap((int)Math.round(current * (.005 + random.nextDouble() * .025)), u));
        boolean down = random.nextBoolean();
        int next = current + (down ? -delta : delta);
        if (next < min) next = Math.min(max, current + delta);
        if (next > max) next = Math.max(min, current - delta);
        return Math.max(min, Math.min(max, next));
    }

    /** Volatility preset for the foreground in-app presentation mode.
     *  0 = gentle (0.25-1.0%), 1 = standard (0.5-3.0%), 2 = strong (2-6%).
     *  Always constrained to 70-130% of the captured reference price.
     */
    public static int nextPrice(int reference, int current, Random random, int volatility) {
        if (volatility == 1) return nextPrice(reference, current, random);
        if (reference <= 0 || current <= 0) throw new IllegalArgumentException("positive prices required");
        int step = unit(reference);
        int lower = Math.max(step, snap((int)Math.round(reference * .70), step));
        int upper = Math.max(lower, snap((int)Math.round(reference * 1.30), step));
        double minRate = volatility <= 0 ? .0025 : .02;
        double spread = volatility <= 0 ? .0075 : .04;
        int delta = Math.max(step, snap((int)Math.round(current*(minRate+random.nextDouble()*spread)),step));
        int next = current + (random.nextBoolean() ? delta : -delta);
        if (next < lower) next = Math.min(upper,current+delta);
        if (next > upper) next = Math.max(lower,current-delta);
        return Math.max(lower,Math.min(upper,next));
    }

    /** Presentation-only event: guarantee a price lower than the target when possible. */
    public static int forcedDeal(int reference, int current, int target) {
        if (reference <= 0 || current <= 0 || target <= 0) throw new IllegalArgumentException("positive prices required");
        int u = unit(reference);
        int min = Math.max(u, snap((int)Math.round(reference * .70), u));
        int desired = snap((int)Math.round(reference * .89), u);
        desired = Math.min(desired, target - u);
        desired = Math.max(min, desired);
        if (desired >= current && current > min) desired = Math.max(min, current - Math.max(u, snap((int)(reference * .05), u)));
        return desired;
    }
}
