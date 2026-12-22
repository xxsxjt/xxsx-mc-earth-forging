package com.xxsx.earth.forging;

import com.xxsx.earth.core.forging.ForgingState;
import com.xxsx.earth.core.forging.StrikeZone;
import java.util.List;

/**
 * Pure TFC-inspired Smithing Anvil minigame engine for Earth: Forging v0.8.0.
 *
 * <p>Players balance 6 distinct hammer techniques (3 left-shift, 3 right-shift) on a 0..100
 * scale to align the workpiece marker inside the plan's green target window while ending
 * on the plan's closing technique sequence and staying inside the alloy's sweet-spot temperature.</p>
 */
public final class AnvilMinigameEngine {

    public static final int SCALE_MIN = 0;
    public static final int SCALE_MAX = 100;
    public static final int INITIAL_CURSOR = 25;

    public enum HammerAction {
        LIGHT_HIT("light_hit", -3, 20, StrikeZone.EDGE),
        MEDIUM_HIT("medium_hit", -6, 26, StrikeZone.EDGE),
        HEAVY_HIT("heavy_hit", -11, 34, StrikeZone.SPINE),
        UPSET("upset", 8, 30, StrikeZone.SPINE),
        DRAW("draw", 13, 32, StrikeZone.EDGE),
        BEND("bend", 16, 36, StrikeZone.TIP);

        private final String id;
        private final int delta;
        private final int heatLossK;
        private final StrikeZone strikeZone;

        HammerAction(String id, int delta, int heatLossK, StrikeZone strikeZone) {
            this.id = id;
            this.delta = delta;
            this.heatLossK = heatLossK;
            this.strikeZone = strikeZone;
        }

        public String id() { return id; }
        public String translationKey() { return "gui.earth_forging.action." + id; }
        public int delta() { return delta; }
        public int heatLossK() { return heatLossK; }
        public StrikeZone strikeZone() { return strikeZone; }

        public static HammerAction byOrdinal(int ordinal) {
            HammerAction[] vals = values();
            if (ordinal < 0 || ordinal >= vals.length) return LIGHT_HIT;
            return vals[ordinal];
        }
    }

    public enum ForgePlan {
        FOLD_ALLOY("fold_alloy", 55, 5, true, HammerAction.HEAVY_HIT, HammerAction.BEND),
        FORGE_LONGSWORD("forge_longsword", 72, 4, true, HammerAction.DRAW, HammerAction.LIGHT_HIT),
        FORGE_WAR_PICK("forge_war_pick", 64, 4, true, HammerAction.UPSET, HammerAction.BEND),
        FORGE_BATTLEAXE("forge_battleaxe", 42, 4, true, HammerAction.HEAVY_HIT, HammerAction.UPSET),
        FORGE_DAGGER("forge_dagger", 68, 4, true, HammerAction.DRAW, HammerAction.MEDIUM_HIT),
        FORGE_SPEAR("forge_spear", 60, 4, true, HammerAction.BEND, HammerAction.DRAW),
        REFORGE_WEAPON("reforge_weapon", 58, 5, true, HammerAction.HEAVY_HIT, HammerAction.LIGHT_HIT),
        RIVET_POMMEL("rivet_pommel", 50, 6, false, HammerAction.UPSET, HammerAction.LIGHT_HIT);

        private final String id;
        private final int targetCenter;
        private final int tolerance;
        private final boolean requiresHot;
        private final HammerAction secondLastRule;
        private final HammerAction lastRule;

        ForgePlan(String id, int targetCenter, int tolerance, boolean requiresHot,
                  HammerAction secondLastRule, HammerAction lastRule) {
            this.id = id;
            this.targetCenter = targetCenter;
            this.tolerance = tolerance;
            this.requiresHot = requiresHot;
            this.secondLastRule = secondLastRule;
            this.lastRule = lastRule;
        }

        public String id() { return id; }
        public String translationKey() { return "gui.earth_forging.plan." + id; }
        public int targetCenter() { return targetCenter; }
        public int tolerance() { return tolerance; }
        public int targetMin() { return Math.max(SCALE_MIN, targetCenter - tolerance); }
        public int targetMax() { return Math.min(SCALE_MAX, targetCenter + tolerance); }
        public boolean requiresHot() { return requiresHot; }
        public HammerAction secondLastRule() { return secondLastRule; }
        public HammerAction lastRule() { return lastRule; }

        public static ForgePlan byOrdinal(int ordinal) {
            ForgePlan[] vals = values();
            if (ordinal < 0 || ordinal >= vals.length) return FOLD_ALLOY;
            return vals[ordinal];
        }
    }

    public enum FinishQuality {
        NOT_READY("not_ready", 0, 0),
        ROUGH("rough", 1, 12),
        GOOD("good", 2, -4),
        PERFECT("perfect", 4, -18);

        private final String id;
        private final int bonusFolds;
        private final int stressAdjustment;

        FinishQuality(String id, int bonusFolds, int stressAdjustment) {
            this.id = id;
            this.bonusFolds = bonusFolds;
            this.stressAdjustment = stressAdjustment;
        }

        public String id() { return id; }
        public String translationKey() { return "gui.earth_forging.quality." + id; }
        public int bonusFolds() { return bonusFolds; }
        public int stressAdjustment() { return stressAdjustment; }
    }

    public record SessionState(
            ForgePlan plan,
            int cursor,
            int lastMove0, // most recent ordinal, -1 if none
            int lastMove1, // second most recent ordinal, -1 if none
            int lastMove2, // third most recent ordinal, -1 if none
            int strikeCount
    ) {
        public static SessionState fresh(ForgePlan plan) {
            return new SessionState(plan == null ? ForgePlan.FOLD_ALLOY : plan, INITIAL_CURSOR, -1, -1, -1, 0);
        }

        public SessionState pushMove(int nextCursor, HammerAction action) {
            int clamped = Math.max(SCALE_MIN, Math.min(SCALE_MAX, nextCursor));
            return new SessionState(plan, clamped, action.ordinal(), lastMove0, lastMove1, Math.min(64, strikeCount + 1));
        }
    }

    public record StrikeResult(
            SessionState nextSession,
            ForgingState nextForgingState,
            boolean inSweetSpot,
            boolean coldWorked,
            boolean overheated,
            int stressAdded
    ) {}

    private AnvilMinigameEngine() {}

    /**
     * Applies one hammer technique on the anvil, updating cursor, move history, temperature,
     * zone strike counters, and alloy-aware thermal stress.
     */
    public static StrikeResult applyStrike(SessionState session, ForgingState state, HammerAction action) {
        SessionState cur = session == null ? SessionState.fresh(ForgePlan.FOLD_ALLOY) : session;
        ForgingState fs = state == null ? ForgingState.ofAlloy(java.util.Map.of("fe", 1000)) : state;
        ForgingMetallurgy.AlloyClass cls = ForgingMetallurgy.classify(fs);

        int tempK = fs.temperatureK();
        boolean sweet = cls.isSweetSpot(tempK);
        boolean overheated = cls.isOverheated(tempK);
        boolean cold = cur.plan().requiresHot() && tempK < cls.minForgeTempK();

        int stressAdded;
        if (!cur.plan().requiresHot()) {
            stressAdded = 0; // Cold riveting / fine planishing
        } else if (overheated) {
            stressAdded = 10;
        } else if (sweet) {
            stressAdded = 0;
        } else if (tempK >= cls.minForgeTempK()) {
            stressAdded = 4;
        } else {
            stressAdded = 16;
        }

        int heatDrop = cur.plan().requiresHot() ? action.heatLossK() : 0;
        int nextTemp = Math.max(ForgingState.AMBIENT_TEMP_K, tempK - heatDrop);

        int nextSpine = fs.spineStrikes() + (action.strikeZone() == StrikeZone.SPINE ? 1 : 0);
        int nextEdge = fs.edgeStrikes() + (action.strikeZone() == StrikeZone.EDGE ? 1 : 0);
        int nextTip = fs.tipStrikes() + (action.strikeZone() == StrikeZone.TIP ? 1 : 0);
        int nextStress = Math.max(0, Math.min(100, fs.structuralStress() + stressAdded));

        ForgingState nextFs = new ForgingState(
                fs.alloyPermille(),
                nextTemp,
                nextSpine,
                nextEdge,
                nextTip,
                fs.quenched(),
                fs.quenchMedium(),
                fs.quenchSpiritPpm(),
                fs.tempered(),
                fs.temperCycles(),
                nextStress,
                fs.foldingCount()
        );

        SessionState nextSession = cur.pushMove(cur.cursor() + action.delta(), action);
        return new StrikeResult(nextSession, nextFs, sweet, cold, overheated, stressAdded);
    }

    /**
     * Evaluates whether the current cursor position and closing technique sequence satisfy the active plan.
     */
    /**
     * Computes a deterministic per-workpiece dynamic target center (base +/- 10, clamped [20..80])
     * from the alloy composition, fold count, and temper cycles so smithing rewards reading the gauge
     * rather than memorizing one static click macro.
     */
    public static int computeDynamicTargetCenter(ForgePlan plan, ForgingState state) {
        if (plan == null) return 50;
        if (state == null) return plan.targetCenter();
        int hash = plan.ordinal() * 31 + state.foldingCount() * 17 + state.temperCycles() * 13;
        var entries = new java.util.ArrayList<>(state.alloyPermille().entrySet());
        entries.sort(java.util.Map.Entry.comparingByKey());
        for (var e : entries) {
            hash = hash * 31 + (e.getKey() == null ? 0 : e.getKey().hashCode()) * 7 + (e.getValue() == null ? 0 : e.getValue());
        }
        // Finalize with Murmur3/splitmix-style avalanche so hash is deterministic across JVM map orderings
        // and free of linear modulo-21 resonance.
        hash ^= (hash >>> 16);
        hash *= 0x45d9f3b;
        hash ^= (hash >>> 16);
        int offset = Math.floorMod(hash, 21) - 10; // [-10..+10]
        return Math.max(20, Math.min(80, plan.targetCenter() + offset));
    }

    public static FinishQuality evaluateFinish(SessionState session) {
        if (session == null) return FinishQuality.NOT_READY;
        return evaluateFinish(session, session.plan().targetCenter());
    }

    public static FinishQuality evaluateFinish(SessionState session, int targetCenter) {
        if (session == null || session.strikeCount() < 2) {
            return FinishQuality.NOT_READY;
        }
        ForgePlan plan = session.plan();
        int clampedTarget = Math.max(20, Math.min(80, targetCenter));
        int dist = Math.abs(session.cursor() - clampedTarget);
        boolean inWindow = dist <= plan.tolerance();
        if (!inWindow) {
            return FinishQuality.NOT_READY;
        }
        boolean lastMatch = session.lastMove0() == plan.lastRule().ordinal();
        boolean secondLastMatch = session.lastMove1() == plan.secondLastRule().ordinal();
        if (lastMatch && secondLastMatch && dist <= Math.max(2, plan.tolerance() - 2)) {
            return FinishQuality.PERFECT;
        }
        if (lastMatch && secondLastMatch) {
            return FinishQuality.GOOD;
        }
        if (lastMatch || secondLastMatch) {
            return FinishQuality.GOOD;
        }
        return FinishQuality.ROUGH;
    }

    /**
     * Helper to verify plan reachability in tests (BFS shortest move sequence).
     */
    public static List<HammerAction> findPerfectSequence(ForgePlan plan, int startCursor) {
        return findPerfectSequence(plan, startCursor, plan.targetCenter());
    }

    public static List<HammerAction> findPerfectSequence(ForgePlan plan, int startCursor, int targetCenter) {
        int clampedTarget = Math.max(20, Math.min(80, targetCenter));
        record Node(int cursor, int prev, int last, List<HammerAction> path) {}
        java.util.ArrayDeque<Node> q = new java.util.ArrayDeque<>();
        boolean[][][] visited = new boolean[101][7][7];
        q.add(new Node(Math.max(0, Math.min(100, startCursor)), 6, 6, List.of()));
        visited[Math.max(0, Math.min(100, startCursor))][6][6] = true;
        while (!q.isEmpty()) {
            Node cur = q.poll();
            if (cur.path().size() >= 2
                    && Math.abs(cur.cursor() - clampedTarget) <= Math.max(2, plan.tolerance() - 2)
                    && cur.last() == plan.lastRule().ordinal()
                    && cur.prev() == plan.secondLastRule().ordinal()) {
                return cur.path();
            }
            if (cur.path().size() >= 10) continue;
            for (HammerAction a : HammerAction.values()) {
                int nc = Math.max(SCALE_MIN, Math.min(SCALE_MAX, cur.cursor() + a.delta()));
                int np = cur.last();
                int nl = a.ordinal();
                if (!visited[nc][np][nl]) {
                    visited[nc][np][nl] = true;
                    java.util.ArrayList<HammerAction> nextPath = new java.util.ArrayList<>(cur.path());
                    nextPath.add(a);
                    q.add(new Node(nc, np, nl, nextPath));
                }
            }
        }
        return List.of();
    }
}
