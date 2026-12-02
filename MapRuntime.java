package com.robloxcloudly.game;

import com.robloxcloudly.Defs;
import com.robloxcloudly.model.Displays;
import com.robloxcloudly.model.PetModels;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** Jedna z 100 map: 5 farm, 9 światów, bossy, jajka. Działa tylko gdy ktoś na niej gra. */
public class MapRuntime {
    public final int idx;
    public final int ox;
    public final UUID[] owners = new UUID[5];
    public boolean active, ready, building;
    final Set<UUID> waiting = new HashSet<>();
    private BuildQueue queue;
    private int spawnDelay = -1;
    private final Random rnd = new Random();

    private static final int W = 9, EGGS = W * Layout.PEDS;
    private final Entity[] bosses = new Entity[W];
    private final int[] bState = new int[W], bRoar = new int[W], bWait = new int[W];
    private final double[] bTx = new double[W], bTz = new double[W];
    private final float[] bYaw = new float[W];
    private final boolean[] eggAlive = new boolean[EGGS];
    private final String[] eggPet = new String[EGGS];
    private final int[] eggTimer = new int[EGGS];

    public MapRuntime(int idx) {
        this.idx = idx;
        this.ox = Layout.ox(idx);
    }

    ServerLevel level() { return GameManager.steal(); }
    String mapTag() { return "rc_m" + idx; }
    String dynTags(String extra) { return Displays.tags("rc", "rc_dyn", mapTag(), extra); }

    public int playerCount() {
        int n = 0;
        for (UUID u : owners) if (u != null) n++;
        return n;
    }

    public int freeFarm() {
        for (int i = 0; i < 5; i++) if (owners[i] == null) return i;
        return -1;
    }

    public int farmOf(UUID u) {
        for (int i = 0; i < 5; i++) if (u.equals(owners[i])) return i;
        return -1;
    }

    // ---------------- cykl życia ----------------
    private String forceCmd(String mode) {
        String a = String.format(Locale.ROOT, "execute in %s run forceload %s %d -26 %d 46", Layout.DIM, mode, ox - 90, ox + 90);
        return a;
    }

    public void activate() {
        if (active) return;
        active = true;
        ready = false;
        GameManager.command(forceCmd("add"));
        GameManager.command(String.format(Locale.ROOT, "execute in %s run forceload add %d %d %d -24", Layout.DIM, ox - 26, Layout.z1(W - 1) - 2, ox + 26));
        boolean built = level().getBlockState(new BlockPos(ox, Layout.BUILT_Y, 44)).is(Blocks.BEDROCK);
        if (built) {
            spawnDelay = 40;
        } else {
            building = true;
            queue = new BuildQueue();
            Layout.buildMap(queue, idx);
        }
    }

    public void deactivate() {
        GameManager.command("kill @e[tag=" + mapTag() + "]");
        GameManager.command(forceCmd("remove"));
        GameManager.command(String.format(Locale.ROOT, "execute in %s run forceload remove %d %d %d -24", Layout.DIM, ox - 26, Layout.z1(W - 1) - 2, ox + 26));
        for (int i = 0; i < W; i++) { bosses[i] = null; bState[i] = 0; }
        for (int i = 0; i < EGGS; i++) { eggAlive[i] = false; eggTimer[i] = 0; }
        active = ready = building = false;
        queue = null;
        spawnDelay = -1;
    }

    public void tick() {
        if (!active) return;
        if (building) {
            if (queue.step(level(), 12000)) {
                level().setBlock(new BlockPos(ox, Layout.BUILT_Y, 44), Blocks.BEDROCK.defaultBlockState(), 2);
                building = false;
                queue = null;
                spawnDelay = 20;
            } else {
                for (UUID u : waiting) {
                    ServerPlayer p = GameManager.player(u);
                    if (p != null) p.sendSystemMessage(Component.literal("Budowanie mapy #" + (idx + 1) + "... chwilka!").withStyle(ChatFormatting.YELLOW), true);
                }
            }
            return;
        }
        if (spawnDelay > 0) {
            if (--spawnDelay == 0) spawnRuntime();
            return;
        }
        if (!ready) return;
        tickBosses();
        tickEggs();
        tickWheel();
    }

    private void spawnRuntime() {
        GameManager.command("kill @e[tag=" + mapTag() + "]");
        for (int w = 0; w < W; w++) spawnBoss(w);
        for (int i = 0; i < EGGS; i++) { eggAlive[i] = false; eggTimer[i] = 1 + i % 5; }
        for (int f = 0; f < 5; f++) { updateLabel(f); updateTreadmill(f); }
        giantTreadmill(Events.treadMult() > 0);
        customEggs.clear();
        wheelSpinning = false;
        wheel(Events.on(Events.WHEEL));
        ready = true;
        for (UUID u : new ArrayList<>(waiting)) {
            ServerPlayer p = GameManager.player(u);
            if (p != null && Objects.equals(GameManager.mapOf(u), idx)) enter(p);
        }
        waiting.clear();
    }

    // ---------------- gracze ----------------
    public void enter(ServerPlayer p) {
        int f = farmOf(p.getUUID());
        if (f < 0) return;
        int fx = Layout.fx(idx, f);
        GameManager.teleport(p, Layout.DIM, fx + 0.5, 65, Layout.SPAWN_Z, 180.0F);
        GameManager.adventure(p);
        GameManager.giveMenu(p);
        spawnPets(p);
        updateLabel(f);
        updateTreadmill(f);
        GameManager.title(p, Displays.text("STEAL AN EGG", "gold", true), Displays.text("Mapa #" + (idx + 1) + " • Farma " + (f + 1), "yellow", false));
        p.sendSystemMessage(Component.literal("★ Witaj na mapie #" + (idx + 1) + "! Kradnij jajka w światach (PPM na jajko), uciekaj przed bossem i zanieś jajko na swoją farmę. Trenuj szybkość na bieżni!").withStyle(ChatFormatting.AQUA));
    }

    public void removePlayer(UUID u) {
        int f = farmOf(u);
        if (f >= 0) {
            owners[f] = null;
            GameManager.command("kill @e[tag=rc_p" + idx + "_" + f + "]");
        }
        waiting.remove(u);
        if (ready && f >= 0) { updateLabel(f); updateTreadmill(f); }
    }

    public void spawnPets(ServerPlayer p) {
        int f = farmOf(p.getUUID());
        if (f < 0 || !ready) return;
        GameManager.command("kill @e[tag=rc_p" + idx + "_" + f + "]");
        List<String> list = PlayerData.get(p.getUUID()).pets;
        for (int i = 0; i < Math.min(PlayerData.MAX_PETS, list.size()); i++) spawnPet(f, i, list.get(i));
    }

    public void spawnPet(int farm, int slot, String name) {
        Defs.PetDef d = Defs.get(name);
        int fx = Layout.fx(idx, farm);
        String variant = Events.petVariant();
        String prefix = variant == null ? "" : variant.toUpperCase(Locale.ROOT) + " ";
        long inc = Math.round(Defs.income(d) * Events.petMult());
        String label = Displays.text2(prefix + d.name() + " ", variant == null ? colorName(d.rarity()) : Events.color(variant), "+" + Defs.fmt(inc) + "/s", "green");
        GameManager.command(Displays.summonModel(Layout.DIM, Layout.slotX(fx, slot) + 0.5, 65.0, Layout.slotZ(slot) + 0.5, 0.0F,
                PetModels.get(d.name(), false), 0.5, dynTags("rc_p" + idx + "_" + farm), label, 0.6, 0.6, 0, variant));
    }

    private void updateLabel(int f) {
        int fx = Layout.fx(idx, f);
        String tag = "rc_l" + idx + "_" + f;
        GameManager.command("kill @e[tag=" + tag + "]");
        String comp;
        if (owners[f] == null) comp = Displays.text("Wolna farma", "gray", true);
        else {
            ServerPlayer p = GameManager.player(owners[f]);
            comp = Displays.text("★ Farma: " + (p != null ? p.getName().getString() : "?") + " ★", "gold", true);
        }
        for (double z : new double[]{-3.5, 20.5}) {
            GameManager.command(String.format(Locale.ROOT, "execute in %s run summon minecraft:text_display %.2f 70.6 %.2f {%s,billboard:\"center\",shadow:1b,background:1073741824,text:%s,transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[1.6f,1.6f,1.6f]}}",
                    Layout.DIM, fx + 0.5, z, dynTags(tag), comp));
        }
    }

    /** Rama bieżni w kolorze poziomu właściciela + ekran z ceną ulepszenia + strefa kliknięcia. */
    public void updateTreadmill(int f) {
        int fx = Layout.fx(idx, f);
        int tier = 0;
        if (owners[f] != null) tier = PlayerData.get(owners[f]).tread;
        BuildQueue q = new BuildQueue();
        Layout.treadmillFrame(q, fx, tier);
        q.step(level(), Integer.MAX_VALUE);
        String tag = "rc_t" + idx + "_" + f;
        GameManager.command("kill @e[tag=" + tag + "]");
        Defs.Tread cur = Defs.TREAD[Math.min(tier, Defs.TREAD.length - 1)];
        String line1 = Displays.text("BIEŻNIA poz. " + (tier + 1) + "  (+" + cur.rate() + " ⚡/s)", "yellow", true);
        String line2 = tier + 1 < Defs.TREAD.length
                ? Displays.text("Kliknij: ulepsz za " + Defs.fmt(Defs.TREAD[tier + 1].cost()) + " monet", "green", true)
                : Displays.text("MAKSYMALNY POZIOM!", "gold", true);
        String fmtTd = "execute in %s run summon minecraft:text_display %.2f %.2f %.2f {%s,billboard:\"center\",shadow:1b,background:1073741824,text:%s,transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[%.2ff,%.2ff,%.2ff]}}";
        GameManager.command(String.format(Locale.ROOT, fmtTd, Layout.DIM, fx + 0.5, 69.4, 30.5, dynTags(tag), line1, 1.1, 1.1, 1.1));
        GameManager.command(String.format(Locale.ROOT, fmtTd, Layout.DIM, fx + 0.5, 68.8, 30.5, dynTags(tag), line2, 0.9, 0.9, 0.9));
        GameManager.command(String.format(Locale.ROOT, "execute in %s run summon minecraft:interaction %.2f 65.0 %.2f {%s,width:3.2f,height:3.0f,response:1b}", Layout.DIM, fx + 0.5, 30.2, dynTags(tag)));
    }

    // ---------------- eventy ----------------
    public void respawnAllPets() {
        for (UUID u : owners) {
            if (u == null) continue;
            ServerPlayer p = GameManager.player(u);
            if (p != null) spawnPets(p);
        }
    }

    public static boolean inGiantTreadmill(int ox, double x, double z) { return x >= ox - 14 && x < ox + 15 && z >= -20 && z < -11; }

    /** Wielka bieżnia przed linią do światów (event). on=false przywraca trawę i ścieżkę. */
    public void giantTreadmill(boolean on) {
        BuildQueue q = new BuildQueue();
        String tag = "rc_g" + idx;
        GameManager.command("kill @e[tag=" + tag + "]");
        net.minecraft.world.level.block.state.BlockState air = Blocks.AIR.defaultBlockState();
        if (on) {
            for (int z = -20; z <= -12; z++)
                q.fill(ox - 14, 64, z, ox + 14, 64, z, (z % 2 == 0 ? Blocks.BLACK_CONCRETE : Blocks.GRAY_CONCRETE).defaultBlockState());
            q.fill(ox - 14, 64, -20, ox - 14, 64, -12, Blocks.YELLOW_CONCRETE.defaultBlockState());
            q.fill(ox + 14, 64, -20, ox + 14, 64, -12, Blocks.YELLOW_CONCRETE.defaultBlockState());
            q.fill(ox - 15, 65, -20, ox - 15, 65, -12, Blocks.GOLD_BLOCK.defaultBlockState());
            q.fill(ox + 15, 65, -20, ox + 15, 65, -12, Blocks.GOLD_BLOCK.defaultBlockState());
            q.step(level(), Integer.MAX_VALUE);
            String m = Events.on(Events.TREAD25) ? "x2.5" : "x2";
            String td = "execute in %s run summon minecraft:text_display %.2f %.2f %.2f {%s,billboard:\"center\",shadow:1b,background:1073741824,text:%s,transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[%.2ff,%.2ff,%.2ff]}}";
            GameManager.command(String.format(Locale.ROOT, td, Layout.DIM, ox + 0.5, 68.5, -15.5, dynTags(tag), Displays.text("WIELKA BIEŻNIA " + m, "gold", true), 2.5, 2.5, 2.5));
            GameManager.command(String.format(Locale.ROOT, td, Layout.DIM, ox + 0.5, 67.4, -15.5, dynTags(tag), Displays.text("Stań tu – trening " + m + " twojej bieżni!", "yellow", true), 1.2, 1.2, 1.2));
        } else {
            q.fill(ox - 14, 64, -20, ox + 14, 64, -12, Blocks.GRASS_BLOCK.defaultBlockState());
            q.fill(ox - 3, 64, -20, ox + 3, 64, -12, Blocks.DIRT_PATH.defaultBlockState());
            q.fill(ox - 15, 65, -20, ox - 15, 65, -12, air);
            q.fill(ox + 15, 65, -20, ox + 15, 65, -12, air);
            q.step(level(), Integer.MAX_VALUE);
        }
    }

    /** Niebo admina – fajerwerki i świecące cząsteczki nad mapą (nic nie daje, tylko wygląda). */
    public void skyShow() {
        int[] colors = {16711680, 16753920, 16776960, 65280, 65535, 255, 16711935};
        for (int k = 0; k < 2; k++) {
            double x = ox - 70 + rnd.nextInt(140), z = -15 + rnd.nextInt(55);
            int c1 = colors[rnd.nextInt(colors.length)], c2 = colors[rnd.nextInt(colors.length)];
            GameManager.command(String.format(Locale.ROOT,
                    "execute in %s run summon minecraft:firework_rocket %.1f 72 %.1f {LifeTime:25,FireworksItem:{id:\"minecraft:firework_rocket\",count:1,components:{\"minecraft:fireworks\":{flight_duration:1,explosions:[{shape:\"large_ball\",colors:[I;%d,%d],has_trail:1b,has_twinkle:1b}]}}}}",
                    Layout.DIM, x, z, c1, c2));
        }
        GameManager.command(String.format(Locale.ROOT, "execute in %s run particle minecraft:end_rod %d 95 10 70 4 30 0 120 force", Layout.DIM, ox));
        GameManager.command(String.format(Locale.ROOT, "execute in %s run particle minecraft:glow %d 90 10 70 6 30 0 80 force", Layout.DIM, ox));
    }

    // ---------------- koło fortuny ----------------
    private static final String[] W_BLOCK = {"black_concrete", "lime_concrete", "yellow_concrete", "light_blue_concrete", "magenta_concrete", "orange_concrete", "white_concrete", "red_concrete"};
    private static final String[] W_TEXT = {"dark_gray", "green", "yellow", "aqua", "light_purple", "gold", "white", "red"};
    private static final String[] W_NAME = {"SECRET OP PET", "1 000 monet", "50 000 monet", "5 000 monet", "1 000 000 monet", "10 000 monet", "+1 TICKET", "250 000 monet"};
    private static final long[] W_COINS = {0, 1000, 50000, 5000, 1000000, 10000, 0, 250000};
    private static final int[] W_WEIGHT = {3, 20, 12, 20, 3, 18, 10, 6};
    private static final double W_R = 2.7, W_H = 1.12;
    private boolean wheelOn, wheelSpinning;
    private double wheelTheta = 0, spinFrom, spinDelta;
    private int spinT, spinResult;
    private UUID spinner;
    private String wheelPet = "Fox";

    private double wx() { return ox - 45.5; }
    private double wy() { return 68.0; }
    private double wz() { return -17.5; }

    public boolean nearWheel(double x, double z) {
        double dx = x - wx(), dz = z - wz();
        return wheelOn && dx * dx + dz * dz < 9.0;
    }

    private String spokeTransform(int n, double thetaDeg) {
        double a = Math.toRadians(n * 22.5 + thetaDeg);
        double dz = 0.002 * (n / 2);
        return String.format(Locale.ROOT, "{translation:[0f,0f,%.4ff],left_rotation:[0f,0f,%.5ff,%.5ff],scale:[%.3ff,%.3ff,0.08f],right_rotation:[0f,0f,0f,1f]}",
                dz, Math.sin(a / 2), Math.cos(a / 2), W_R, W_H);
    }

    /** Stawia / usuwa koło fortuny na mapie. */
    public void wheel(boolean on) {
        wheelOn = on;
        String tag = "rc_w" + idx;
        GameManager.command("kill @e[tag=" + tag + "]");
        int cx = ox - 46, cz = -18;
        BuildQueue q = new BuildQueue();
        if (!on) {
            q.fill(cx - 5, 64, cz - 3, cx + 5, 64, cz + 3, Blocks.GRASS_BLOCK.defaultBlockState());
            q.fill(cx - 5, 65, cz - 3, cx + 5, 72, cz + 3, Blocks.AIR.defaultBlockState());
            q.step(level(), Integer.MAX_VALUE);
            return;
        }
        q.fill(cx - 5, 64, cz - 3, cx + 5, 64, cz + 3, Blocks.POLISHED_BLACKSTONE.defaultBlockState());
        q.fill(cx - 3, 65, cz, cx - 3, 70, cz, Blocks.GOLD_BLOCK.defaultBlockState());
        q.fill(cx + 4, 65, cz, cx + 4, 70, cz, Blocks.GOLD_BLOCK.defaultBlockState());
        q.set(cx - 3, 71, cz, Blocks.SEA_LANTERN.defaultBlockState());
        q.set(cx + 4, 71, cz, Blocks.SEA_LANTERN.defaultBlockState());
        q.step(level(), Integer.MAX_VALUE);
        String tags = Displays.tags("rc", "rc_dyn", mapTag(), tag);
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT, "execute in %s run summon minecraft:block_display %.2f %.2f %.2f {%s,Passengers:[", Layout.DIM, wx(), wy(), wz(), tags));
        for (int n = 0; n < 16; n++) {
            sb.append(String.format(Locale.ROOT, "{id:\"minecraft:block_display\",%s,block_state:{Name:\"minecraft:%s\"},brightness:{sky:15,block:12},teleport_duration:0,transformation:%s},",
                    Displays.tags("rc", "rc_dyn", mapTag(), tag, tag + "_" + n), W_BLOCK[n / 2], spokeTransform(n, wheelTheta)));
        }
        for (int i = 0; i < 16; i++) {
            double a = Math.toRadians(i * 22.5);
            sb.append(String.format(Locale.ROOT, "{id:\"minecraft:block_display\",%s,block_state:{Name:\"minecraft:gold_block\"},transformation:{translation:[%.3ff,%.3ff,-0.02f],left_rotation:[0f,0f,0f,1f],scale:[0.22f,0.22f,0.14f],right_rotation:[0f,0f,0f,1f]}},",
                    tags, Math.cos(a) * 2.95 - 0.11, Math.sin(a) * 2.95 - 0.11));
        }
        sb.append(String.format(Locale.ROOT, "{id:\"minecraft:block_display\",%s,block_state:{Name:\"minecraft:gold_block\"},transformation:{translation:[-0.3f,-0.3f,0.05f],left_rotation:[0f,0f,0f,1f],scale:[0.6f,0.6f,0.1f],right_rotation:[0f,0f,0f,1f]}},", tags));
        sb.append(String.format(Locale.ROOT, "{id:\"minecraft:block_display\",%s,block_state:{Name:\"minecraft:red_concrete\"},brightness:{sky:15,block:15},transformation:{translation:[0f,%.3ff,0.08f],left_rotation:[0f,0f,0.38268f,0.92388f],scale:[0.4f,0.4f,0.1f],right_rotation:[0f,0f,0f,1f]}}", tags, 3.05 - 0.2828));
        sb.append("]}");
        GameManager.command(sb.toString());
        GameManager.command(String.format(Locale.ROOT, "execute in %s run summon minecraft:interaction %.2f 65.0 %.2f {%s,width:6.0f,height:6.2f,response:1b}", Layout.DIM, wx(), wz(), tags));
        String td = "execute in %s run summon minecraft:text_display %.2f %.2f %.2f {%s,billboard:\"center\",shadow:1b,background:1073741824,text:%s,transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[%.2ff,%.2ff,%.2ff]}}";
        GameManager.command(String.format(Locale.ROOT, td, Layout.DIM, wx(), 72.4, wz(), tags, Displays.text("★ KOŁO FORTUNY ★", "gold", true), 2.2, 2.2, 2.2));
        GameManager.command(String.format(Locale.ROOT, td, Layout.DIM, wx(), 64.8, wz() + 1.2, tags, Displays.text("Kliknij koło z ticketem, aby zakręcić!", "yellow", true), 0.9, 0.9, 0.9));
        for (int k = 0; k < 8; k++) {
            GameManager.command(String.format(Locale.ROOT, td, Layout.DIM, wx() + 5.6, 70.6 - k * 0.42, wz(), tags, Displays.text("■ " + W_NAME[k], W_TEXT[k], true), 0.7, 0.7, 0.7));
        }
        newWheelPet();
    }

    private void newWheelPet() {
        int w = rnd.nextInt(5);
        wheelPet = Defs.pick(w, net.minecraft.util.RandomSource.create()).name();
        String tag = "rc_wl" + idx;
        GameManager.command("kill @e[tag=" + tag + "]");
        if (!wheelOn) return;
        Defs.PetDef d = Defs.get(wheelPet);
        String td = "execute in %s run summon minecraft:text_display %.2f %.2f %.2f {%s,billboard:\"center\",shadow:1b,background:1073741824,text:%s,transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[1.2f,1.2f,1.2f]}}";
        GameManager.command(String.format(Locale.ROOT, td, Layout.DIM, wx(), 71.5, wz(), Displays.tags("rc", "rc_dyn", mapTag(), "rc_w" + idx, tag),
                Displays.text2("Przynieś: ", "white", d.name() + " Egg = 1 TICKET", colorName(d.rarity()))));
    }

    /** Kliknięcie w koło: oddaj jajko = ticket, albo zakręć ticketem. */
    public void wheelClick(ServerPlayer p) {
        PlayerData data = PlayerData.get(p.getUUID());
        net.minecraft.world.entity.player.Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (Items2.kind(s).equals("egg") && Items2.eggPet(s).equals(wheelPet)) {
                int map = Items2.eggMap(s), slot = Items2.eggSlot(s);
                Items2.removeOne(p, s);
                if (map == idx) release(slot, 100);
                data.tickets++;
                GameManager.sound(p, "minecraft:entity.experience_orb.pickup", 0.8F);
                GameManager.title(p, Displays.text("+1 TICKET", "gold", true), Displays.text("Masz ticketów: " + data.tickets + " – kliknij koło, aby zakręcić!", "yellow", false));
                newWheelPet();
                PlayerData.save(p.getUUID());
                return;
            }
        }
        if (wheelSpinning) { GameManager.message(p, "spin", Component.literal("Koło się kręci, poczekaj!").withStyle(ChatFormatting.YELLOW)); return; }
        if (data.tickets <= 0) {
            GameManager.message(p, "noticket", Component.literal("Nie masz ticketu! Przynieś " + wheelPet + " Egg do koła.").withStyle(ChatFormatting.RED));
            return;
        }
        data.tickets--;
        int total = 0;
        for (int w : W_WEIGHT) total += w;
        int r = rnd.nextInt(total), k = 0;
        while (r >= W_WEIGHT[k]) { r -= W_WEIGHT[k]; k++; }
        spinResult = k;
        spinner = p.getUUID();
        double target = 90 - (k * 45 + 22.5) + (rnd.nextDouble() - 0.5) * 30;
        double cur = ((wheelTheta % 360) + 360) % 360;
        double delta = ((target - cur) % 360 + 360) % 360;
        spinFrom = wheelTheta;
        spinDelta = delta + 360 * 4;
        spinT = 0;
        wheelSpinning = true;
        GameManager.title(p, Displays.text("KRĘCIMY!", "gold", true), Displays.text("Powodzenia!", "yellow", false));
    }

    private static final int SPIN_TICKS = 90;

    private void tickWheel() {
        if (!wheelSpinning) return;
        spinT++;
        if (spinT % 2 == 0 || spinT >= SPIN_TICKS) {
            double nt = Math.min(1.0, (spinT + 2) / (double) SPIN_TICKS);
            double ease = 1 - Math.pow(1 - nt, 3);
            wheelTheta = spinFrom + spinDelta * ease;
            for (int n = 0; n < 16; n++) {
                GameManager.command(String.format(Locale.ROOT, "execute in %s run data merge entity @e[tag=rc_w%d_%d,limit=1] {start_interpolation:0,interpolation_duration:2,transformation:%s}",
                        Layout.DIM, idx, n, spokeTransform(n, wheelTheta)));
            }
            if (spinT % 4 == 0 && nt < 0.95)
                GameManager.command(String.format(Locale.ROOT, "execute in %s run playsound minecraft:block.note_block.hat master @a %.1f %.1f %.1f 1 %.2f", Layout.DIM, wx(), wy(), wz(), 1.0 + nt * 0.8));
        }
        if (spinT >= SPIN_TICKS + 4) {
            wheelSpinning = false;
            ServerPlayer p = GameManager.player(spinner);
            if (p != null) wheelPrize(p, spinResult);
        }
    }

    private void wheelPrize(ServerPlayer p, int k) {
        PlayerData data = PlayerData.get(p.getUUID());
        GameManager.command(String.format(Locale.ROOT, "execute in %s run particle minecraft:totem_of_undying %.1f %.1f %.1f 2 2 0.5 0.4 80 force", Layout.DIM, wx(), wy(), wz()));
        if (k == 0) {
            Defs.PetDef op = Defs.OP_PETS.get(rnd.nextInt(Defs.OP_PETS.size()));
            if (data.pets.size() < PlayerData.MAX_PETS) {
                data.pets.add(op.name());
                data.found.add(op.name());
                int f = farmOf(p.getUUID());
                if (f >= 0) spawnPet(f, data.pets.size() - 1, op.name());
            } else {
                data.coins += 2000000;
                p.sendSystemMessage(Component.literal("Farma pełna – zamiast peta dostajesz 2 000 000 monet!").withStyle(ChatFormatting.GOLD));
            }
            GameManager.sound(p, "minecraft:ui.toast.challenge_complete", 1.0F);
            GameManager.title(p, Displays.text("SECRET OP!", "dark_purple", true), Displays.text(op.name() + " • +" + Defs.fmt(Defs.income(op)) + "/s", "light_purple", true));
            GameManager.server.getPlayerList().broadcastSystemMessage(Component.literal("★★★ " + p.getName().getString() + " wylosował SECRET OP: " + op.name() + " na kole fortuny! ★★★").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD), false);
        } else if (k == 6) {
            data.tickets++;
            GameManager.sound(p, "minecraft:entity.player.levelup", 1.4F);
            GameManager.title(p, Displays.text("+1 TICKET", "white", true), Displays.text("Kręć jeszcze raz!", "yellow", false));
        } else {
            data.coins += W_COINS[k];
            GameManager.sound(p, "minecraft:entity.player.levelup", 1.0F);
            GameManager.title(p, Displays.text("+" + Defs.fmt(W_COINS[k]) + " MONET", W_TEXT[k], true), Displays.text("Koło fortuny", "gold", false));
            if (W_COINS[k] >= 1000000)
                GameManager.server.getPlayerList().broadcastSystemMessage(Component.literal("★ " + p.getName().getString() + " wygrał " + Defs.fmt(W_COINS[k]) + " monet na kole fortuny!").withStyle(ChatFormatting.GOLD), false);
        }
        PlayerData.save(p.getUUID());
    }

    // ---------------- jajka od admina ----------------
    private record CustomEgg(int id, double x, double z, String pet) {}
    private final List<CustomEgg> customEggs = new ArrayList<>();
    private int customId = 0;

    /** Admin stawia jajko w miejscu, gdzie stoi – każdy może je ukraść (bez bossa). */
    public void placeEgg(String pet, double x, double y, double z) {
        Defs.PetDef d = Defs.get(pet);
        int id = customId++;
        String tag = "rc_c" + idx + "_" + id;
        String label = Displays.text2(d.name() + " Egg ", colorName(d.rarity()), "[" + Defs.RAR[d.rarity()] + "] od admina!", "light_purple");
        GameManager.command(Displays.summonModel(Layout.DIM, x, y, z, rnd.nextFloat() * 360.0F, PetModels.egg(d.world(), d.rarity()), 0.42, dynTags(tag), label, 0.7, 1.0, 0));
        GameManager.command(String.format(Locale.ROOT, "execute in %s run summon minecraft:interaction %.2f %.2f %.2f {%s,width:1.3f,height:1.4f,response:1b}", Layout.DIM, x, y, z, dynTags(tag)));
        customEggs.add(new CustomEgg(id, x, z, d.name()));
    }

    /** Kliknięcie w jajko admina. @return true jeśli to było takie jajko */
    public boolean takeCustom(ServerPlayer p, double x, double z) {
        for (CustomEgg c : customEggs) {
            double dx = c.x() - x, dz = c.z() - z;
            if (dx * dx + dz * dz < 1.0) {
                if (!Items2.findEgg(p).isEmpty()) {
                    GameManager.message(p, "one", Component.literal("Możesz nieść tylko jedno jajko naraz!").withStyle(ChatFormatting.RED));
                    return true;
                }
                customEggs.remove(c);
                GameManager.command("kill @e[tag=rc_c" + idx + "_" + c.id() + "]");
                p.getInventory().add(Items2.egg(c.pet(), idx, -2));
                Defs.PetDef d = Defs.get(c.pet());
                GameManager.title(p, Displays.text(d.name() + " Egg", colorName(d.rarity()), true), Displays.text("Zanieś je na swoją farmę!", "yellow", false));
                return true;
            }
        }
        return false;
    }

    /** Odnawia wszystkie puste piedestały od razu. */
    public void refillEggs() {
        for (int i = 0; i < EGGS; i++) if (!eggAlive[i] && eggTimer[i] >= 0) eggTimer[i] = 0;
    }

    /** Czy kliknięta encja to uchwyt bieżni na farmie f. */
    public boolean nearTreadmill(int f, double x, double z) {
        int fx = Layout.fx(idx, f);
        double dx = x - (fx + 0.5), dz = z - 30.2;
        return dx * dx + dz * dz < 2.0;
    }

    static String colorName(int r) {
        return switch (r) {
            case 0 -> "gray";
            case 1 -> "green";
            case 2 -> "blue";
            case 3 -> "light_purple";
            case 4 -> "gold";
            case 5 -> "red";
            case 6 -> "aqua";
            case 7 -> "dark_gray";
            default -> "yellow";
        };
    }

    // ---------------- jajka ----------------
    public int[] pedPos(int slot) {
        int w = slot / Layout.PEDS, p = slot % Layout.PEDS;
        return new int[]{ox + Layout.PED[w][p][0], Layout.PED[w][p][1]};
    }

    /** Najbliższy piedestał do pozycji (dla kliknięcia w strefę jajka). */
    public int slotNear(double x, double z) {
        int best = -1;
        double bd = 4.0;
        for (int i = 0; i < EGGS; i++) {
            int[] pp = pedPos(i);
            double d = (pp[0] + 0.5 - x) * (pp[0] + 0.5 - x) + (pp[1] + 0.5 - z) * (pp[1] + 0.5 - z);
            if (d < bd) { bd = d; best = i; }
        }
        return best;
    }

    private void tickEggs() {
        for (int i = 0; i < EGGS; i++) {
            if (!eggAlive[i] && eggTimer[i] >= 0) {
                if (eggTimer[i] > 0) eggTimer[i]--;
                else spawnEgg(i);
            }
        }
    }

    private void spawnEgg(int slot) {
        Defs.PetDef d = Defs.pick(slot / Layout.PEDS, net.minecraft.util.RandomSource.create());
        int[] pp = pedPos(slot);
        String tag = "rc_e" + idx + "_" + slot;
        String label = Displays.text2(d.name() + " Egg ", colorName(d.rarity()), "[" + Defs.RAR[d.rarity()] + "] +" + Defs.fmt(Defs.income(d)) + "/s", "green");
        GameManager.command(Displays.summonModel(Layout.DIM, pp[0] + 0.5, 66.0, pp[1] + 0.5, rnd.nextFloat() * 360.0F,
                PetModels.egg(d.world(), d.rarity()), 0.42, dynTags(tag), label, 0.7, 1.0, 0));
        GameManager.command(String.format(Locale.ROOT, "execute in %s run summon minecraft:interaction %.2f 66.0 %.2f {%s,width:1.3f,height:1.4f,response:1b}",
                Layout.DIM, pp[0] + 0.5, pp[1] + 0.5, dynTags(tag)));
        eggAlive[slot] = true;
        eggPet[slot] = d.name();
        eggTimer[slot] = 0;
    }

    /** Gracz kradnie jajko z danego slotu. */
    public void take(ServerPlayer p, int slot) {
        if (slot < 0 || slot >= EGGS || !eggAlive[slot]) return;
        String pet = eggPet[slot];
        GameManager.command("kill @e[tag=rc_e" + idx + "_" + slot + "]");
        eggAlive[slot] = false;
        eggTimer[slot] = -1;
        p.getInventory().add(Items2.egg(pet, idx, slot));
        int w = slot / Layout.PEDS;
        if (bState[w] == 0 || bState[w] == 3) { bState[w] = 1; bRoar[w] = 20; }
        Entity b = bosses[w];
        if (b != null) GameManager.command(String.format(Locale.ROOT, "execute in %s run playsound minecraft:entity.ravager.roar hostile @a %.1f %.1f %.1f 3 0.7", Layout.DIM, b.getX(), b.getY(), b.getZ()));
        Defs.PetDef d = Defs.get(pet);
        GameManager.title(p, Displays.text("UCIEKAJ!", "red", true), Displays.text(Defs.WORLDS.get(w).boss() + " cię goni! Biegnij z " + d.name() + " Egg do farmy!", "yellow", false));
    }

    /** Jajko z danego slotu wraca do puli po n tickach. */
    public void release(int slot, int ticks) {
        if (slot >= 0 && slot < EGGS && !eggAlive[slot]) eggTimer[slot] = ticks;
    }

    // ---------------- bossy ----------------
    private double homeX() { return ox + 0.5; }
    private double homeZ(int w) { return Layout.z1(w) + 18.5; }

    private void spawnBoss(int w) {
        Defs.WorldDef wd = Defs.WORLDS.get(w);
        String tag = "rc_b" + idx + "_" + w;
        GameManager.command("kill @e[tag=" + tag + "]");
        double hx = homeX(), hz = homeZ(w);
        String label = Displays.text2("BOSS: " + wd.boss() + " ", "dark_red", "⚡" + wd.bossSpeed(), "yellow");
        GameManager.command(Displays.summonModel(Layout.DIM, hx, 65.0, hz, 180.0F, PetModels.get(wd.boss(), true), 0.5 * wd.bossScale(),
                dynTags(tag), label, 1.4, 1.5, 2));
        bosses[w] = findRoot(hx, 65.0, hz);
        bState[w] = 0;
        bTx[w] = hx;
        bTz[w] = hz;
        bYaw[w] = 180.0F;
    }

    private Entity findRoot(double x, double y, double z) {
        List<Entity> list = level().getEntities((Entity) null, new AABB(x - 0.4, y - 0.4, z - 0.4, x + 0.4, y + 0.4, z + 0.4),
                e -> e.getType() == EntityType.BLOCK_DISPLAY && !e.getPassengers().isEmpty());
        return list.isEmpty() ? null : list.get(0);
    }

    private static double bossStep(int w) {
        return 4.3 * 1.3 * Defs.velOf(Defs.WORLDS.get(w).bossSpeed()) / 16.0 / 20.0;
    }

    private void moveBoss(int w, double tx, double tz, double step) {
        Entity b = bosses[w];
        double dx = tx - b.getX(), dz = tz - b.getZ(), d = Math.sqrt(dx * dx + dz * dz);
        if (d < 1.0E-3) return;
        double s = Math.min(step, d);
        b.setPos(b.getX() + dx / d * s, 65.0, b.getZ() + dz / d * s);
        face(w, (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F);
    }

    private void face(int w, float yaw) {
        float diff = Math.abs(((yaw - bYaw[w]) % 360 + 540) % 360 - 180);
        if (diff < 4) return;
        bYaw[w] = yaw;
        Entity b = bosses[w];
        b.setYRot(yaw);
        for (Entity p : b.getPassengers()) p.setYRot(yaw);
    }

    private ServerPlayer chaseTarget(int w) {
        int z0 = Layout.z0(w), z1 = Layout.z1(w);
        for (UUID u : owners) {
            if (u == null) continue;
            ServerPlayer p = GameManager.player(u);
            if (p == null) continue;
            ItemStack egg = Items2.findEgg(p);
            if (egg.isEmpty() || Items2.eggMap(egg) != idx) continue;
            if (Items2.eggSlot(egg) < 0 || Items2.eggSlot(egg) / Layout.PEDS != w) continue;
            if (p.getZ() <= z0 + 1.0 && p.getZ() >= z1) return p;
        }
        return null;
    }

    private void tickBosses() {
        for (int w = 0; w < W; w++) {
            Entity b = bosses[w];
            if (b == null || b.isRemoved()) {
                if (GameManager.ticks() % 100 == w) spawnBoss(w);
                continue;
            }
            ServerPlayer target = chaseTarget(w);
            double hx = homeX(), hz = homeZ(w);
            double step = bossStep(w);
            switch (bState[w]) {
                case 1 -> { // ryk
                    if (target == null) { bState[w] = 3; break; }
                    face(w, (float) (Math.atan2(target.getZ() - b.getZ(), target.getX() - b.getX()) * (180.0 / Math.PI)) - 90.0F);
                    if (--bRoar[w] <= 0) bState[w] = 2;
                }
                case 2 -> { // pościg
                    if (target == null) { bState[w] = 3; break; }
                    moveBoss(w, target.getX(), target.getZ(), step);
                    double cx = Math.max(ox - 22.0, Math.min(ox + 23.0, b.getX()));
                    double cz = Math.max(Layout.z1(w) + 1.5, Math.min(Layout.z0(w) - 0.5, b.getZ()));
                    b.setPos(cx, 65.0, cz);
                    double catchR = 1.4 + Defs.WORLDS.get(w).bossScale() * 0.5;
                    double dx = b.getX() - target.getX(), dz = b.getZ() - target.getZ();
                    if (dx * dx + dz * dz < catchR * catchR) caught(target, w);
                }
                case 3 -> { // powrót
                    if (target != null) { bState[w] = 2; break; }
                    moveBoss(w, hx, hz, step * 0.5);
                    double dx = b.getX() - hx, dz = b.getZ() - hz;
                    if (dx * dx + dz * dz < 1.0) { bState[w] = 0; bWait[w] = 40; }
                }
                default -> { // spacer
                    if (target != null) { bState[w] = 1; bRoar[w] = 20; break; }
                    if (bWait[w] > 0) { bWait[w]--; break; }
                    moveBoss(w, bTx[w], bTz[w], 0.12);
                    double dx = b.getX() - bTx[w], dz = b.getZ() - bTz[w];
                    if (dx * dx + dz * dz < 1.0) {
                        bWait[w] = 30 + rnd.nextInt(60);
                        bTx[w] = hx + rnd.nextInt(29) - 14;
                        bTz[w] = hz + rnd.nextInt(21) - 10;
                    }
                }
            }
        }
    }

    private void caught(ServerPlayer p, int w) {
        GameManager.removeEggs(p);
        GameManager.teleport(p, Layout.DIM, ox + 0.5, 65.0, Layout.z0(w) + 3.5, 0.0F);
        bState[w] = 3;
        GameManager.command("execute as " + p.getUUID() + " at @s run particle minecraft:explosion ~ ~1 ~ 0.3 0.3 0.3 0 3");
        GameManager.sound(p, "minecraft:block.anvil.land", 0.6F);
        GameManager.title(p, Displays.text("ZŁAPANY!", "dark_red", true), Displays.text("Boss zabrał jajko. Potrenuj szybkość na bieżni!", "gray", false));
    }

    // ---------------- wyklucie ----------------
    public void hatch(ServerPlayer p, ItemStack egg) {
        int f = farmOf(p.getUUID());
        if (f < 0) return;
        PlayerData data = PlayerData.get(p.getUUID());
        if (data.pets.size() >= PlayerData.MAX_PETS) {
            GameManager.message(p, "full", Component.literal("Farma pełna (30/30)! Sprzedaj pety w Indeksie (Menu).").withStyle(ChatFormatting.RED));
            return;
        }
        String pet = Items2.eggPet(egg);
        int slot = Items2.eggSlot(egg);
        boolean stolen = Items2.eggMap(egg) >= 0;
        Items2.removeOne(p, egg);
        if (stolen) release(slot, 100 + rnd.nextInt(160));
        Defs.PetDef d = Defs.get(pet);
        boolean isNew = !data.found.contains(d.name());
        data.pets.add(d.name());
        data.found.add(d.name());
        data.eggs++;
        if (stolen) data.stolen++;
        spawnPet(f, data.pets.size() - 1, d.name());
        int fx = Layout.fx(idx, f), s = data.pets.size() - 1;
        GameManager.command(String.format(Locale.ROOT, "execute in %s run particle minecraft:totem_of_undying %.1f 66 %.1f 0.6 0.8 0.6 0.3 60 force",
                Layout.DIM, Layout.slotX(fx, s) + 0.5, Layout.slotZ(s) + 0.5));
        GameManager.sound(p, "minecraft:entity.player.levelup", 1.0F);
        GameManager.title(p, Displays.text(d.name(), colorName(d.rarity()), true),
                Displays.text("Wykluł się! " + Defs.RAR[d.rarity()] + " • +" + Defs.fmt(Defs.income(d)) + "/s", "white", false));
        if (isNew) p.sendSystemMessage(Component.literal("✦ NOWY PET w Indeksie: " + d.name() + "!").withStyle(ChatFormatting.YELLOW));
        if (d.rarity() >= 6) {
            GameManager.server.getPlayerList().broadcastSystemMessage(Component.literal("★ " + p.getName().getString() + " wykluł " + Defs.RAR[d.rarity()] + ": " + d.name() + "!").withStyle(Defs.RFMT[d.rarity()], ChatFormatting.BOLD), false);
        }
        PlayerData.save(p.getUUID());
    }
}
