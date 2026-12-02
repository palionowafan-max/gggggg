package com.robloxcloudly.game;

import com.robloxcloudly.model.Displays;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Eventy włączane przez admina. Działają na wszystkich mapach naraz. */
public final class Events {
    private Events() {}

    public static final String TREAD2 = "tread2", TREAD25 = "tread25", SKY = "sky", GOLD = "gold", DIAMOND = "diamond", RAINBOW = "rainbow";
    public static final String WHEEL = "wheel";
    public static final String[] ALL = {TREAD2, TREAD25, SKY, GOLD, DIAMOND, RAINBOW};
    private static final Map<String, Long> ACTIVE = new LinkedHashMap<>();

    public static boolean on(String e) { return ACTIVE.containsKey(e); }

    public static String name(String e) {
        return switch (e) {
            case TREAD2 -> "Wielka bieżnia x2";
            case TREAD25 -> "Wielka bieżnia x2.5";
            case SKY -> "Niebo admina";
            case GOLD -> "GOLD pety x1.5";
            case DIAMOND -> "DIAMOND pety x2";
            case RAINBOW -> "RAINBOW pety x5";
            case WHEEL -> "Koło fortuny";
            default -> e;
        };
    }

    public static String color(String e) {
        return switch (e) {
            case TREAD2, TREAD25 -> "yellow";
            case SKY -> "light_purple";
            case GOLD, WHEEL -> "gold";
            case DIAMOND -> "aqua";
            default -> "red";
        };
    }

    /** Mnożnik wielkiej bieżni (0 = brak eventu). */
    public static double treadMult() { return on(TREAD25) ? 2.5 : on(TREAD2) ? 2.0 : 0.0; }

    public static String petVariant() { return on(RAINBOW) ? "rainbow" : on(DIAMOND) ? "diamond" : on(GOLD) ? "gold" : null; }

    public static double petMult() { return on(RAINBOW) ? 5.0 : on(DIAMOND) ? 2.0 : on(GOLD) ? 1.5 : 1.0; }

    public static void toggle(String e, ServerPlayer admin) {
        boolean turnOn = !on(e);
        boolean treadGroup = e.equals(TREAD2) || e.equals(TREAD25);
        boolean petGroup = e.equals(GOLD) || e.equals(DIAMOND) || e.equals(RAINBOW);
        if (turnOn) {
            if (treadGroup) { ACTIVE.remove(TREAD2); ACTIVE.remove(TREAD25); }
            if (petGroup) { ACTIVE.remove(GOLD); ACTIVE.remove(DIAMOND); ACTIVE.remove(RAINBOW); }
            ACTIVE.put(e, GameManager.ticks());
            GameManager.announce(Displays.text("EVENT: " + name(e).toUpperCase(), color(e), true), Displays.text("włączony przez admina!", "white", false));
        } else {
            ACTIVE.remove(e);
            GameManager.announce(Displays.text("Koniec eventu", "gray", true), Displays.text(name(e), color(e), false));
        }
        for (MapRuntime m : new ArrayList<>(GameManager.MAPS.values())) {
            if (!m.ready) continue;
            if (treadGroup) m.giantTreadmill(treadMult() > 0);
            if (petGroup) m.respawnAllPets();
            if (e.equals(WHEEL)) m.wheel(on(WHEEL));
        }
    }

    public static void tick(long ticks) {
        if (on(SKY) && ticks % 40 == 0) {
            for (MapRuntime m : new ArrayList<>(GameManager.MAPS.values())) if (m.ready) m.skyShow();
        }
    }

    /** Linijki do scoreboardu: nazwa + ile minut trwa. */
    public static List<String[]> lines() {
        List<String[]> out = new ArrayList<>();
        for (Map.Entry<String, Long> en : ACTIVE.entrySet()) {
            long min = (GameManager.ticks() - en.getValue()) / 1200;
            out.add(new String[]{"• " + name(en.getKey()) + " (" + min + " min)", color(en.getKey())});
        }
        return out;
    }

    public static void clear() { ACTIVE.clear(); }
}
