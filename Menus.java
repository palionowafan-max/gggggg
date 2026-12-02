package com.robloxcloudly.game;

import com.robloxcloudly.Defs;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.IntConsumer;

/** Wszystkie menu (w skrzynce): wybór mapy, menu główne, sklep, indeks. */
public final class Menus {
    private Menus() {}

    static MutableComponent t(String s, ChatFormatting... f) { return Component.literal(s).withStyle(f); }

    static ItemStack icon(Item item, int count, Component name, Component... lore) {
        return Items2.named(item, count, name, lore);
    }

    static PlayerData d(ServerPlayer p) { return PlayerData.get(p.getUUID()); }

    static ItemStack filler() { return icon(Items.GRAY_STAINED_GLASS_PANE, 1, Component.literal(" ")); }

    static void open(ServerPlayer p, String title, int rows, SimpleContainer c, IntConsumer click) {
        MenuType<?> type = rows == 3 ? MenuType.GENERIC_9x3 : MenuType.GENERIC_9x6;
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new GuiMenu(type, id, inv, c, rows, click), Component.literal(title)));
    }

    static void click(ServerPlayer p) { GameManager.sound(p, "minecraft:ui.button.click", 1.0F); }

    // ---------------- wybór mapy ----------------
    public static void openServers(ServerPlayer p, int page) {
        SimpleContainer c = new SimpleContainer(54);
        for (int i = 45; i < 54; i++) c.setItem(i, filler());
        for (int i = 0; i < 45; i++) {
            int idx = page * 45 + i;
            if (idx >= GameManager.MAPS_COUNT) break;
            int n = GameManager.playersOn(idx);
            Item it = n >= 5 ? Items.RED_WOOL : n > 0 ? Items.YELLOW_WOOL : Items.LIME_WOOL;
            c.setItem(i, icon(it, Math.max(1, n), t("Mapa #" + (idx + 1), ChatFormatting.WHITE, ChatFormatting.BOLD),
                    t("Gracze: " + n + "/5", n >= 5 ? ChatFormatting.RED : ChatFormatting.GREEN),
                    t(n >= 5 ? "Pełna!" : "Kliknij, aby dołączyć", ChatFormatting.GRAY)));
        }
        int pages = (GameManager.MAPS_COUNT + 44) / 45;
        if (page > 0) c.setItem(45, icon(Items.ARROW, 1, t("« Poprzednia strona", ChatFormatting.YELLOW)));
        if (page < pages - 1) c.setItem(53, icon(Items.ARROW, 1, t("Następna strona »", ChatFormatting.YELLOW)));
        c.setItem(49, icon(Items.NETHER_STAR, 1, t("★ Szybka gra", ChatFormatting.GOLD, ChatFormatting.BOLD), t("Dołącz do mapy z wolnym miejscem", ChatFormatting.GRAY)));
        open(p, "Steal an Egg – mapy (" + (page + 1) + "/" + pages + ")", 6, c, slot -> {
            click(p);
            if (slot < 45) {
                int idx = page * 45 + slot;
                if (idx < GameManager.MAPS_COUNT) { p.closeContainer(); GameManager.join(p, idx); }
            } else if (slot == 45 && page > 0) openServers(p, page - 1);
            else if (slot == 53 && page < pages - 1) openServers(p, page + 1);
            else if (slot == 49) { p.closeContainer(); GameManager.join(p, GameManager.quickMap()); }
        });
    }

    // ---------------- menu główne ----------------
    public static void openMain(ServerPlayer p) {
        SimpleContainer c = new SimpleContainer(27);
        for (int i = 0; i < 27; i++) c.setItem(i, filler());
        c.setItem(10, icon(Items.EMERALD, 1, t("Sklep", ChatFormatting.GREEN, ChatFormatting.BOLD), t("Bieżnie i szlaki (mnożniki do 5x)", ChatFormatting.GRAY)));
        c.setItem(12, icon(Items.BOOK, 1, t("Indeks petów", ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), t("Zobacz i sprzedawaj pety", ChatFormatting.GRAY)));
        c.setItem(14, icon(Items.GRASS_BLOCK, 1, t("Teleport na farmę", ChatFormatting.YELLOW, ChatFormatting.BOLD)));
        c.setItem(16, icon(Items.COMPASS, 1, t("Wróć do lobby", ChatFormatting.AQUA, ChatFormatting.BOLD)));
        c.setItem(22, icon(Items.PAPER, 1, t("Twoje statystyki", ChatFormatting.WHITE, ChatFormatting.BOLD),
                t("Monety: " + Defs.fmt(d(p).coins), ChatFormatting.GOLD),
                t("Szybkość: ⚡" + (int) d(p).speed, ChatFormatting.YELLOW),
                t("Pety: " + d(p).pets.size() + "/30", ChatFormatting.GREEN),
                t("Dochód: +" + Defs.fmt(d(p).income()) + "/s", ChatFormatting.DARK_GREEN),
                t("Bieżnia: " + Defs.TREAD[Math.min(d(p).tread, Defs.TREAD.length - 1)].name(), ChatFormatting.GRAY)));
        boolean vip = Defs.isVip(p.getName().getString());
        boolean admin = Defs.isAdmin(p.getName().getString());
        if (admin) c.setItem(18, icon(Items.COMMAND_BLOCK, 1, t("Panel admina", ChatFormatting.RED, ChatFormatting.BOLD)));
        if (vip) c.setItem(4, icon(Items.SNIFFER_EGG, 1, t("Pety (creative)", ChatFormatting.AQUA, ChatFormatting.BOLD), t("Bierz dowolne pety", ChatFormatting.GRAY)));
        open(p, "robloxcloudly.gg – Menu", 3, c, slot -> {
            click(p);
            if (slot == 4 && vip) { openPets(p, 0); return; }
            if (slot == 18 && admin) { openAdmin(p); return; }
            switch (slot) {
                case 10 -> openShop(p);
                case 12 -> openIndex(p, 0);
                case 14 -> { p.closeContainer(); GameManager.toFarm(p); }
                case 16 -> { p.closeContainer(); GameManager.toLobby(p); }
                default -> {}
            }
        });
    }

    // ---------------- sklep ----------------
    private static final Item[] TREAD_ICONS = {Items.OAK_PLANKS, Items.COBBLESTONE, Items.IRON_BLOCK, Items.GOLD_BLOCK, Items.DIAMOND_BLOCK, Items.MAGMA_BLOCK, Items.PURPUR_BLOCK};
    private static final Item[] TRAIL_ICONS = {Items.WHITE_DYE, Items.LIME_DYE, Items.NOTE_BLOCK, Items.BLAZE_POWDER, Items.SNOWBALL, Items.SOUL_LANTERN, Items.LIGHTNING_ROD, Items.PINK_DYE, Items.END_ROD};

    public static void openShop(ServerPlayer p) {
        SimpleContainer c = new SimpleContainer(54);
        for (int i = 0; i < 54; i++) c.setItem(i, filler());
        PlayerData pd = d(p);
        c.setItem(4, icon(Items.GOLD_INGOT, 1, t("Monety: " + Defs.fmt(pd.coins), ChatFormatting.GOLD, ChatFormatting.BOLD),
                t("Szybkość: ⚡" + (int) pd.speed, ChatFormatting.YELLOW)));
        c.setItem(9, icon(Items.LADDER, 1, t("BIEŻNIE ➜", ChatFormatting.YELLOW, ChatFormatting.BOLD), t("Szybszy trening szybkości", ChatFormatting.GRAY)));
        int owned = pd.tread;
        for (int i = 0; i < Defs.TREAD.length; i++) {
            Defs.Tread tr = Defs.TREAD[i];
            Component status = i <= owned ? t("✔ Masz", ChatFormatting.GREEN)
                    : i == owned + 1 ? t("Cena: " + Defs.fmt(tr.cost()) + " monet – kliknij, aby kupić", pd.coins >= tr.cost() ? ChatFormatting.GOLD : ChatFormatting.RED)
                    : t("Najpierw kup poprzednią", ChatFormatting.DARK_GRAY);
            c.setItem(10 + i, icon(TREAD_ICONS[i], 1, t(tr.name(), i <= owned ? ChatFormatting.GREEN : ChatFormatting.WHITE, ChatFormatting.BOLD),
                    t("+" + tr.rate() + " ⚡ szybkości na sekundę", ChatFormatting.YELLOW), status));
        }
        c.setItem(27, icon(Items.BLAZE_POWDER, 1, t("SZLAKI ➜", ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), t("Mnożą trening na bieżni (max 5x)", ChatFormatting.GRAY),
                t("Kliknij posiadany, aby założyć / zdjąć", ChatFormatting.GRAY)));
        for (int i = 0; i < Defs.TRAILS.length; i++) {
            Defs.Trail tr = Defs.TRAILS[i];
            boolean has = pd.trails.contains(i), on = has && pd.trail == i;
            Component status = on ? t("✔ ZAŁOŻONY (kliknij, aby zdjąć)", ChatFormatting.GREEN)
                    : has ? t("Masz – kliknij, aby założyć", ChatFormatting.AQUA)
                    : t("Cena: " + Defs.fmt(tr.cost()) + " monet", pd.coins >= tr.cost() ? ChatFormatting.GOLD : ChatFormatting.RED);
            ItemStack ic = icon(TRAIL_ICONS[i], 1, t(tr.name(), on ? ChatFormatting.GREEN : ChatFormatting.WHITE, ChatFormatting.BOLD),
                    t("Trening x" + tr.mult(), ChatFormatting.LIGHT_PURPLE), status);
            if (on) ic.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            c.setItem(36 + i, ic);
        }
        c.setItem(49, icon(Items.BARRIER, 1, t("« Wróć", ChatFormatting.RED)));
        open(p, "Sklep – bieżnie i szlaki", 6, c, slot -> {
            click(p);
            if (slot == 49) { openMain(p); return; }
            int i = slot - 10;
            if (i >= 0 && i < Defs.TREAD.length) {
                if (i == d(p).tread + 1) GameManager.buyTread(p);
                openShop(p);
                return;
            }
            int k = slot - 36;
            if (k >= 0 && k < Defs.TRAILS.length) {
                GameManager.trailClick(p, k);
                openShop(p);
            }
        });
    }

    // ---------------- pety z "creative" (tylko VIP) ----------------
    public static void openPets(ServerPlayer p, int world) { openPets(p, world, false); }

    public static void openPets(ServerPlayer p, int world, boolean place) {
        if (!Defs.isVip(p.getName().getString())) {
            p.sendSystemMessage(t("Nie masz dostępu do tego menu.", ChatFormatting.RED));
            return;
        }
        SimpleContainer c = new SimpleContainer(54);
        for (int i = 9; i < 54; i++) c.setItem(i, filler());
        for (int w = 0; w < Defs.WORLDS.size(); w++) {
            Defs.WorldDef wd = Defs.WORLDS.get(w);
            c.setItem(w, icon(WORLD_ICONS[w], 1, t((w == world ? "▶ " : "") + wd.name(), w == world ? ChatFormatting.GOLD : ChatFormatting.WHITE, ChatFormatting.BOLD)));
        }
        List<Defs.PetDef> eggs = Defs.WORLDS.get(world).eggs();
        for (int k = 0; k < eggs.size() && k < 8; k++) {
            Defs.PetDef pd = eggs.get(k);
            ItemStack ic = icon(Items.SNIFFER_EGG, 1, t(pd.name(), Defs.RFMT[pd.rarity()], ChatFormatting.BOLD),
                    t(Defs.RAR[pd.rarity()], Defs.RFMT[pd.rarity()]), t("+" + Defs.fmt(Defs.income(pd)) + " monet/s", ChatFormatting.GREEN),
                    place ? t("Kliknij – jajko staje tam, gdzie stoisz", ChatFormatting.YELLOW) : t("Kliknij – dostajesz jajko", ChatFormatting.YELLOW),
                    place ? t("Każdy może je ukraść (bez bossa)", ChatFormatting.GRAY) : t("Zanieś je na farmę, wykluje się", ChatFormatting.GRAY));
            Items2.eggModel(ic, pd.rarity());
            c.setItem(19 + k, ic);
        }
        c.setItem(49, icon(Items.NETHER_STAR, 1, t("Pety z creative", ChatFormatting.AQUA, ChatFormatting.BOLD), t("Tylko dla: " + String.join(", ", Defs.VIP), ChatFormatting.GRAY)));
        if (Defs.isAdmin(p.getName().getString())) c.setItem(45, icon(Items.BARRIER, 1, t("« Panel admina", ChatFormatting.RED)));
        open(p, (place ? "Postaw jajko na mapie – " : "Pety (creative) – ") + Defs.WORLDS.get(world).name(), 6, c, slot -> {
            click(p);
            if (slot < 9 && slot < Defs.WORLDS.size()) { openPets(p, slot, place); return; }
            if (slot == 45 && Defs.isAdmin(p.getName().getString())) { openAdmin(p); return; }
            int k = slot - 19;
            if (k < 0 || k >= eggs.size() || k >= 8) return;
            String pet = eggs.get(k).name();
            if (place) {
                Integer idx = GameManager.mapOf(p.getUUID());
                MapRuntime m = idx == null ? null : GameManager.MAPS.get(idx);
                if (m == null || !m.ready) { p.sendSystemMessage(t("Musisz stać na mapie Steal an Egg!", ChatFormatting.RED)); return; }
                m.placeEgg(pet, p.getX(), p.getY(), p.getZ());
                p.sendSystemMessage(t("Postawiono " + pet + " Egg na mapie #" + (idx + 1) + ".", ChatFormatting.GREEN));
            } else {
                p.getInventory().add(Items2.egg(pet, -1, -1));
                p.sendSystemMessage(t("Dostajesz " + pet + " Egg – zanieś je na swoją farmę!", ChatFormatting.GREEN));
            }
        });
    }

    // ---------------- panel admina ----------------
    private static final Item[] EVENT_ICONS = {Items.LADDER, Items.GOLDEN_BOOTS, Items.FIREWORK_ROCKET, Items.GOLD_BLOCK, Items.DIAMOND_BLOCK, Items.AMETHYST_CLUSTER};

    public static void openAdmin(ServerPlayer p) {
        if (!Defs.isAdmin(p.getName().getString())) { p.sendSystemMessage(t("Nie masz dostępu.", ChatFormatting.RED)); return; }
        SimpleContainer c = new SimpleContainer(54);
        for (int i = 0; i < 54; i++) c.setItem(i, filler());
        c.setItem(4, icon(Items.COMMAND_BLOCK, 1, t("PANEL ADMINA – STEAL AN EGG", ChatFormatting.RED, ChatFormatting.BOLD), t("Tylko dla: " + String.join(", ", Defs.ADMINS), ChatFormatting.GRAY)));
        c.setItem(10, icon(Items.OAK_SIGN, 1, t("Wiadomość na środku ekranu", ChatFormatting.YELLOW, ChatFormatting.BOLD), t("Gotowe wiadomości + własna", ChatFormatting.GRAY),
                t("Własna: /admin ogloszenie <tekst>", ChatFormatting.DARK_GRAY)));
        ItemStack e1 = icon(Items.SNIFFER_EGG, 1, t("Jajka do ekwipunku", ChatFormatting.GREEN, ChatFormatting.BOLD), t("Bierz dowolne jajko", ChatFormatting.GRAY));
        Items2.eggModel(e1, 6);
        c.setItem(12, e1);
        ItemStack e2 = icon(Items.SNIFFER_EGG, 1, t("Jajka na mapie", ChatFormatting.AQUA, ChatFormatting.BOLD), t("Stawia jajko tam, gdzie stoisz", ChatFormatting.GRAY));
        Items2.eggModel(e2, 8);
        c.setItem(14, e2);
        c.setItem(16, icon(Items.CLOCK, 1, t("Odnów jajka na mapie", ChatFormatting.GOLD, ChatFormatting.BOLD), t("Wszystkie piedestały od razu", ChatFormatting.GRAY)));
        c.setItem(27, icon(Items.BLAZE_POWDER, 1, t("EVENTY ➜", ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), t("Kliknij, aby włączyć / wyłączyć", ChatFormatting.GRAY),
                t("Działają na wszystkich mapach", ChatFormatting.GRAY)));
        for (int i = 0; i < Events.ALL.length; i++) {
            String ev = Events.ALL[i];
            boolean on = Events.on(ev);
            String desc = switch (ev) {
                case Events.TREAD2 -> "Wielka bieżnia przed linią: 2x twoja bieżnia";
                case Events.TREAD25 -> "Wielka bieżnia przed linią: 2.5x twoja bieżnia";
                case Events.SKY -> "Fajerwerki i światła na niebie (nic nie daje)";
                case Events.GOLD -> "Wszystkie pety złote – dochód x1.5";
                case Events.DIAMOND -> "Wszystkie pety diamentowe – dochód x2";
                default -> "Wszystkie pety tęczowe – dochód x5";
            };
            ItemStack ic = icon(EVENT_ICONS[i], 1, t(Events.name(ev), on ? ChatFormatting.GREEN : ChatFormatting.WHITE, ChatFormatting.BOLD),
                    t(desc, ChatFormatting.GRAY), on ? t("✔ WŁĄCZONY – kliknij, aby wyłączyć", ChatFormatting.GREEN) : t("Kliknij, aby włączyć", ChatFormatting.YELLOW));
            if (on) ic.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            c.setItem(28 + i + (i >= 3 ? 1 : 0), ic);
        }
        c.setItem(46, icon(Items.LILY_PAD, 1, t("Animacja: FROG UPDATE", ChatFormatting.GREEN, ChatFormatting.BOLD),
                t("Wszyscy gracze oglądają filmik (ok. 33 s)", ChatFormatting.GRAY), t(Cinematic.isRunning() ? "Trwa – kliknij, aby przerwać" : "Kliknij, aby odpalić", ChatFormatting.YELLOW)));
        boolean wheelOn = Events.on(Events.WHEEL);
        ItemStack wh = icon(Items.TARGET, 1, t("Koło fortuny", wheelOn ? ChatFormatting.GREEN : ChatFormatting.WHITE, ChatFormatting.BOLD),
                t("Przynieś jajko = ticket, zakręć: Secret OP albo monety", ChatFormatting.GRAY), wheelOn ? t("✔ STOI NA MAPACH – kliknij, aby zabrać", ChatFormatting.GREEN) : t("Kliknij, aby postawić na mapach", ChatFormatting.YELLOW));
        if (wheelOn) wh.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        c.setItem(52, wh);
        c.setItem(49, icon(Items.BARRIER, 1, t("Zamknij", ChatFormatting.RED)));
        open(p, "Panel admina – Steal an Egg", 6, c, slot -> {
            click(p);
            switch (slot) {
                case 10 -> openAnnounce(p);
                case 12 -> openPets(p, 0, false);
                case 14 -> openPets(p, 0, true);
                case 16 -> {
                    Integer idx = GameManager.mapOf(p.getUUID());
                    MapRuntime m = idx == null ? null : GameManager.MAPS.get(idx);
                    if (m == null || !m.ready) p.sendSystemMessage(t("Musisz stać na mapie Steal an Egg!", ChatFormatting.RED));
                    else { m.refillEggs(); p.sendSystemMessage(t("Jajka odnowione na mapie #" + (idx + 1) + ".", ChatFormatting.GREEN)); }
                }
                case 49 -> p.closeContainer();
                case 46 -> {
                    p.closeContainer();
                    if (Cinematic.isRunning()) Cinematic.stop(); else Cinematic.start(p);
                }
                case 52 -> { Events.toggle(Events.WHEEL, p); openAdmin(p); }
                default -> {
                    int i = slot - 28;
                    if (i >= 4) i--;
                    if (slot >= 28 && slot <= 34 && slot != 31 && i >= 0 && i < Events.ALL.length) {
                        Events.toggle(Events.ALL[i], p);
                        openAdmin(p);
                    }
                }
            }
        });
    }

    private static final String[][] PRESETS = {
            {"EVENT WYSTARTOWAŁ!", "gold", "Sprawdź tablicę po prawej", "yellow"},
            {"ADMIN ABUSE!", "red", "Admin jest na serwerze!", "white"},
            {"KRADNIJCIE JAJKA!", "green", "Nowe jajka na piedestałach", "yellow"},
            {"Witajcie na Robloxmc!", "aqua", "Miłej gry!", "white"},
            {"RESTART ZA 5 MINUT", "red", "Zapiszcie postęp", "gray"},
            {"RESTART ZA 1 MINUTĘ", "dark_red", "Zaraz wracamy!", "gray"},
    };

    public static void openAnnounce(ServerPlayer p) {
        if (!Defs.isAdmin(p.getName().getString())) return;
        SimpleContainer c = new SimpleContainer(27);
        for (int i = 0; i < 27; i++) c.setItem(i, filler());
        for (int i = 0; i < PRESETS.length; i++) {
            c.setItem(10 + i, icon(Items.PAPER, 1, t(PRESETS[i][0], ChatFormatting.getByName(PRESETS[i][1]) != null ? ChatFormatting.getByName(PRESETS[i][1]) : ChatFormatting.WHITE, ChatFormatting.BOLD),
                    t(PRESETS[i][2], ChatFormatting.GRAY), t("Kliknij – pokaż wszystkim na środku ekranu", ChatFormatting.YELLOW)));
        }
        c.setItem(4, icon(Items.WRITABLE_BOOK, 1, t("Własna wiadomość", ChatFormatting.YELLOW, ChatFormatting.BOLD), t("Wpisz na czacie:", ChatFormatting.GRAY), t("/admin ogloszenie Twój tekst", ChatFormatting.WHITE)));
        c.setItem(22, icon(Items.BARRIER, 1, t("« Panel admina", ChatFormatting.RED)));
        open(p, "Wiadomości na środku ekranu", 3, c, slot -> {
            click(p);
            if (slot == 22) { openAdmin(p); return; }
            int i = slot - 10;
            if (i >= 0 && i < PRESETS.length) {
                GameManager.announce(com.robloxcloudly.model.Displays.text(PRESETS[i][0], PRESETS[i][1], true), com.robloxcloudly.model.Displays.text(PRESETS[i][2], PRESETS[i][3], false));
            }
        });
    }

    // ---------------- indeks ----------------
    private static final Item[] RARITY_ICONS = {Items.LIGHT_GRAY_WOOL, Items.LIME_WOOL, Items.BLUE_WOOL, Items.PURPLE_WOOL, Items.ORANGE_WOOL, Items.RED_WOOL, Items.CYAN_WOOL, Items.BLACK_WOOL, Items.YELLOW_WOOL};

    private static final Item[] WORLD_ICONS = {Items.GRASS_BLOCK, Items.WATER_BUCKET, Items.SAND, Items.JUNGLE_LOG, Items.SNOW_BLOCK, Items.MAGMA_BLOCK, Items.PRISMARINE, Items.BONE_BLOCK, Items.END_STONE};

    public static void openIndex(ServerPlayer p, int world) {
        SimpleContainer c = new SimpleContainer(54);
        for (int i = 9; i < 54; i++) c.setItem(i, filler());
        for (int w = 0; w < Defs.WORLDS.size(); w++) {
            Defs.WorldDef wd = Defs.WORLDS.get(w);
            c.setItem(w, icon(WORLD_ICONS[w], 1, t((w == world ? "▶ " : "") + wd.name(), w == world ? ChatFormatting.GOLD : ChatFormatting.WHITE, ChatFormatting.BOLD),
                    t("Wymagana szybkość: ⚡" + wd.req(), ChatFormatting.YELLOW), t("Boss: " + wd.boss(), ChatFormatting.RED)));
        }
        List<String> pets = d(p).pets;
        Set<String> found = d(p).found;
        List<Defs.PetDef> eggs = Defs.WORLDS.get(world).eggs();
        for (int k = 0; k < eggs.size() && k < 8; k++) {
            Defs.PetDef d = eggs.get(k);
            int cnt = 0;
            for (String s : pets) if (s.equals(d.name())) cnt++;
            long inc = Defs.income(d);
            List<Component> lore = new ArrayList<>();
            lore.add(t(Defs.RAR[d.rarity()], Defs.RFMT[d.rarity()], ChatFormatting.BOLD));
            lore.add(t("+" + Defs.fmt(inc) + " monet/s", ChatFormatting.GREEN));
            lore.add(t("Masz: " + cnt, ChatFormatting.WHITE));
            if (cnt > 0) lore.add(t("Kliknij, aby sprzedać 1 za " + Defs.fmt(inc * 25), ChatFormatting.GOLD));
            ItemStack ic = icon(Defs.EGG_TEXTURES ? Items.SNIFFER_EGG : RARITY_ICONS[d.rarity()], Math.max(1, cnt), found.contains(d.name()) ? t(d.name(), Defs.RFMT[d.rarity()], ChatFormatting.BOLD) : t("???", ChatFormatting.DARK_GRAY), lore.toArray(new Component[0]));
            Items2.eggModel(ic, d.rarity());
            c.setItem(19 + k, ic);
        }
        c.setItem(49, icon(Items.PAPER, 1, t("Odkryte: " + found.size() + "/" + Defs.PETS.size(), ChatFormatting.AQUA, ChatFormatting.BOLD),
                t("Na farmie: " + pets.size() + "/30", ChatFormatting.GREEN), t("Dochód: +" + Defs.fmt(d(p).income()) + "/s", ChatFormatting.DARK_GREEN)));
        c.setItem(45, icon(Items.BARRIER, 1, t("« Wróć", ChatFormatting.RED)));
        open(p, "Indeks – " + Defs.WORLDS.get(world).name(), 6, c, slot -> {
            click(p);
            if (slot < 9 && slot < Defs.WORLDS.size()) { openIndex(p, slot); return; }
            if (slot == 45) { openMain(p); return; }
            int k = slot - 19;
            if (k < 0 || k >= eggs.size() || k >= 8) return;
            Defs.PetDef pd = eggs.get(k);
            List<String> list = d(p).pets;
            int at = list.lastIndexOf(pd.name());
            if (at < 0) return;
            list.remove(at);
            long v = Defs.income(pd) * 25;
            d(p).coins += v;
            PlayerData.save(p.getUUID());
            p.sendSystemMessage(t("Sprzedano " + pd.name() + " za " + Defs.fmt(v) + " monet.", ChatFormatting.GOLD));
            Integer idx = GameManager.mapOf(p.getUUID());
            MapRuntime m = idx == null ? null : GameManager.MAPS.get(idx);
            if (m != null && m.ready) m.spawnPets(p);
            openIndex(p, world);
        });
    }
}
