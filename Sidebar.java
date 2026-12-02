package com.robloxcloudly.game;

import com.robloxcloudly.Defs;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.numbers.BlankFormat;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.protocol.game.ClientboundResetScorePacket;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Tablica po prawej stronie ekranu (jak na serwerach): ROBLOXMC + czas, gracz, jajka, monety, eventy... */
public final class Sidebar {
    private Sidebar() {}

    private static final String OBJ = "robloxmc";
    private static final Scoreboard DUMMY = new Scoreboard();
    private static Objective objective;
    private static final Map<UUID, Integer> SHOWN_LINES = new HashMap<>();
    private static final Map<UUID, Long> JOIN_TICK = new HashMap<>();

    private static Objective objective() {
        if (objective == null) {
            objective = new Objective(DUMMY, OBJ, ObjectiveCriteria.DUMMY,
                    Component.literal("ROBLOXMC").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    ObjectiveCriteria.RenderType.INTEGER, false, BlankFormat.INSTANCE);
        }
        return objective;
    }

    public static void joined(ServerPlayer p) { JOIN_TICK.put(p.getUUID(), GameManager.ticks()); }

    public static void forget(UUID id) { SHOWN_LINES.remove(id); JOIN_TICK.remove(id); }

    private static MutableComponent lit(String s, ChatFormatting... f) { return Component.literal(s).withStyle(f); }

    private static MutableComponent kv(String k, String v, ChatFormatting vc) {
        return lit(k, ChatFormatting.GRAY).append(lit(v, vc));
    }

    public static void update(ServerPlayer p) {
        UUID id = p.getUUID();
        PlayerData d = PlayerData.get(id);
        Integer shown = SHOWN_LINES.get(id);
        if (shown == null) {
            p.connection.send(new ClientboundSetObjectivePacket(objective(), 0));
            p.connection.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, objective()));
            shown = 0;
        }
        long join = JOIN_TICK.getOrDefault(id, GameManager.ticks());
        long min = (GameManager.ticks() - join) / 1200;
        String czas = min >= 60 ? (min / 60) + " h " + (min % 60) + " min" : min + " min";
        Integer map = GameManager.mapOf(id);

        List<Component> lines = new ArrayList<>();
        lines.add(lit(" "));
        lines.add(lit("⌚ ", ChatFormatting.YELLOW).append(kv("Czas: ", czas, ChatFormatting.YELLOW)));
        lines.add(lit("☺ ", ChatFormatting.AQUA).append(kv("Gracz: ", p.getName().getString(), ChatFormatting.AQUA)));
        lines.add(lit("  "));
        lines.add(lit("⚑ ", ChatFormatting.GOLD).append(kv("Jajka: ", String.valueOf(d.eggs), ChatFormatting.GOLD)));
        lines.add(kv("  Ukradzione: ", String.valueOf(d.stolen), ChatFormatting.RED));
        lines.add(kv("  Monety: ", Defs.fmt(d.coins), ChatFormatting.YELLOW));
        lines.add(kv("  Szybkość: ", "⚡" + (int) d.speed, ChatFormatting.AQUA));
        lines.add(kv("  Pety: ", d.pets.size() + "/30", ChatFormatting.GREEN));
        lines.add(kv("  Dochód: ", "+" + Defs.fmt(d.income() * Events.petMult()) + "/s", ChatFormatting.DARK_GREEN));
        if (d.tickets > 0 || Events.on(Events.WHEEL)) lines.add(kv("  Tickety: ", String.valueOf(d.tickets), ChatFormatting.LIGHT_PURPLE));
        lines.add(lit("   "));
        lines.add(kv("Jesteś na: ", map != null ? "MAPA #" + (map + 1) : "LOBBY", ChatFormatting.GREEN));
        List<String[]> ev = Events.lines();
        if (ev.isEmpty()) lines.add(kv("Eventy: ", "brak", ChatFormatting.DARK_GRAY));
        else {
            lines.add(lit("Eventy:", ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
            for (String[] e : ev) lines.add(Component.literal(e[0]).withStyle(st -> st.withColor(ChatFormatting.getByName(e[1]) != null ? ChatFormatting.getByName(e[1]) : ChatFormatting.WHITE)));
        }
        if (lines.size() > 15) lines = lines.subList(0, 15);

        int n = lines.size();
        for (int i = 0; i < n; i++) {
            p.connection.send(new ClientboundSetScorePacket("l" + i, OBJ, n - i, Optional.of(lines.get(i)), Optional.<NumberFormat>empty()));
        }
        for (int i = n; i < shown; i++) p.connection.send(new ClientboundResetScorePacket("l" + i, OBJ));
        SHOWN_LINES.put(id, n);
    }
}
