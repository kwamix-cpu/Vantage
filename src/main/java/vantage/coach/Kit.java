package vantage.coach;

/**
 * Which coaching fits which kit (1.3.3-beta.13). One matrix for everything the coach says: live tips, the after-fight
 * "Work on" and "Why you lost", the breakdown, coach replay moments and the Coach page lists. A tip only shows in a
 * kit whose Profile scores the skill it's about (Profile.visible is the source of truth), or that has the items it's
 * about (CoachMode flags). So a Crystal player never hears about jump resets or w-taps, and a Sword player never
 * hears about shields.
 */
public final class Kit {
    private Kit() {}

    /** Does this kit score this Profile skill? */
    public static boolean has(int skill, CoachMode m) { return Profile.applies(skill, m); }

    public static boolean has(int skill) { return has(skill, CoachMode.current()); }

    /** Melee spacing and first-hit trades matter (not Crystal, Mace or Spear Mace). */
    public static boolean melee(CoachMode m) { return has(Profile.SPACING, m); }

    /** Kits where armour is mended with XP in the fight. */
    public static boolean mending(CoachMode m) {
        return m == CoachMode.NETH_POT || m == CoachMode.DIA_POT || m == CoachMode.SMP || m == CoachMode.DIA_SMP || m == CoachMode.CRYSTAL;
    }

    /** Kits with a bow or crossbow finish. */
    public static boolean ranged(CoachMode m) {
        return m == CoachMode.AXE || m == CoachMode.UHC || m == CoachMode.SMP || m == CoachMode.DIA_SMP;
    }

    private static boolean any(String f, String... prefixes) {
        for (String p : prefixes) if (p.endsWith(":") ? f.startsWith(p) : f.equals(p) || f.startsWith(p + ":")) return true;
        return false;
    }

    /**
     * Does a live tip family fit this kit? Families not listed here (backing off, chasing, edges, third players,
     * engaging, the kit's own advice and focus lines, the after-fight lines) fit every kit.
     */
    public static boolean fits(String f, CoachMode m) {
        // ------------------------------------------------ sword-style melee
        if (any(f, "reset:", "jr:")) return has(Profile.RESETS, m);
        if (any(f, "urgent:comboed", "urgent:low", "plan:flyout", "plan:rising", "plan:momentum", "plan:strafekb", "plan:falling", "read:kb:"))
            return has(Profile.KNOCKBACK, m);
        if (any(f, "combo:", "delay:", "doublehit", "plan:recombo", "plan:broke", "crit:combo")) return has(Profile.COMBOS, m);
        if (any(f, "wtap", "stap", "sprintcut")) return has(Profile.SPRINT, m);
        if (any(f, "crit:", "chase:crit", "air:", "urgent:critout")) return has(Profile.CRITS, m);
        if (any(f, "aim:", "hitselect", "read:strafe", "strafe:")) return has(Profile.AIM, m);
        if (any(f, "zone", "space:", "3block", "read:spacer", "reach:", "plan:whiff")) return has(Profile.SPACING, m);
        if (any(f, "plan:first", "plan:firstwon", "read:opener", "plan:open")) return has(Profile.FIRST, m) || melee(m);
        if (any(f, "mom:", "plan:mo:", "plan:autopilot", "plan:deflect", "plan:deflectgood", "read:rhythm", "read:spam", "read:wait",
                "plan:ahead", "plan:behind", "plan:long", "ping:")) return melee(m);
        // high ground: wrong advice in Crystal, where low ground is safer
        if (any(f, "plan:high", "plan:low")) return m != CoachMode.CRYSTAL && melee(m);
        if (any(f, "setup:tilt")) return m == CoachMode.NETH_POT || m == CoachMode.DIA_POT;
        if (any(f, "setup:")) return m != CoachMode.CRYSTAL;
        // ------------------------------------------------ items
        if (any(f, "shield:", "read:shield", "axe:")) return m.has(CoachMode.Flag.SHIELD);
        if (any(f, "util:", "keys:water", "keys:hotbar", "style:")) return m.has(CoachMode.Flag.UTIL);
        if (any(f, "gap:", "keys:gaps")) return m.has(CoachMode.Flag.GAP);
        if (any(f, "plan:eat", "plan:heal", "heal:", "habit:")) return m.heals();
        if (any(f, "pot:")) return m.has(CoachMode.Flag.SPLASH);
        if (any(f, "mend:")) return mending(m);
        if (any(f, "slam:", "mace:", "plan:smash")) return m.has(CoachMode.Flag.MACE);
        if (any(f, "wind:")) return m.has(CoachMode.Flag.WIND);
        if (any(f, "spear:")) return m.has(CoachMode.Flag.SPEAR);
        if (any(f, "pop:", "plan:retotem", "totem:")) return m.has(CoachMode.Flag.TOTEM);
        if (any(f, "pearl:", "plan:pearled")) return m.has(CoachMode.Flag.PEARL);
        if (any(f, "crystal:")) return m == CoachMode.CRYSTAL;
        if (any(f, "range:")) return false; // Bow and rod isn't coached since 1.3.6-beta.24
        return true;
    }

    /**
     * Shared Coach page lines carry a skill tag ("@RESETS Melee basics|Jump reset: ..."): kept only in kits that score
     * that skill, with the tag taken off. Untagged lines pass.
     */
    static String[] filter(String[] lines, CoachMode m) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String l : lines) {
            if (!l.startsWith("@")) { out.add(l); continue; }
            int sp = l.indexOf(' ');
            String tag = l.substring(1, sp);
            boolean ok = switch (tag) {
                case "RESETS" -> has(Profile.RESETS, m);
                case "SPRINT" -> has(Profile.SPRINT, m);
                case "COMBOS" -> has(Profile.COMBOS, m);
                case "KNOCKBACK" -> has(Profile.KNOCKBACK, m);
                case "CRITS" -> has(Profile.CRITS, m);
                case "SPACING" -> has(Profile.SPACING, m);
                case "FIRST" -> has(Profile.FIRST, m) || melee(m);
                default -> true;
            };
            if (ok) out.add(l.substring(sp + 1));
        }
        return out.toArray(new String[0]);
    }
}
