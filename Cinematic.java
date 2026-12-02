package com.robloxcloudly.game;

import com.robloxcloudly.model.Displays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Animacja "FROG UPDATE COMING SOON" (z panelu admina).
 * Steve idzie, żabka podskakuje, Steve ją przygniata, pojawia się portal, wyskakuje 25 żab,
 * Steve ucieka na koniec mapy, wielka żaba go połyka, ciemny ekran + napis.
 * Scena jest w wymiarze lobby na x=3000. Gracze oglądają jako spectator przez kamerę.
 */
public final class Cinematic {
    private Cinematic() {}

    private static final double X0 = 3000, Y = 101, Z0 = 0.5;
    private static final int FROGS = 25, END = 660;
    private static boolean running;
    private static int t;
    private static final List<Viewer> VIEWERS = new ArrayList<>();
    private static final Set<UUID> VIEWER_IDS = new HashSet<>();
    private static final double[][] FROG_DATA = new double[FROGS][3]; // lane z, speed, phase
    private static final Random RND = new Random();

    private record Viewer(UUID id, String dim, double x, double y, double z, float yaw, String mode) {}

    public static boolean isRunning() { return running; }
    public static boolean isViewer(UUID id) { return VIEWER_IDS.contains(id); }

    private static void c(String cmd) { GameManager.command("execute in " + Lobby.DIM + " run " + cmd); }
    private static String f(double v) { return String.format(Locale.ROOT, "%.3f", v); }

    // ---------------- start ----------------
    public static void start(ServerPlayer admin) {
        if (running) { admin.sendSystemMessage(net.minecraft.network.chat.Component.literal("Animacja już trwa!")); return; }
        ServerLevel l = GameManager.lobby();
        c(String.format(Locale.ROOT, "forceload add %d -24 %d 24", (int) X0 - 90, (int) X0 + 40));
        for (int x = (int) X0 - 90; x <= X0 + 40; x += 16) for (int z = -24; z <= 24; z += 16) l.getBlockState(new BlockPos(x, 100, z));
        if (!l.getBlockState(new BlockPos((int) X0, 100, 0)).is(Blocks.GRASS_BLOCK)) buildStage(l);
        c("kill @e[tag=cin]");
        setPortal(l, false);

        VIEWERS.clear();
        VIEWER_IDS.clear();
        for (ServerPlayer p : GameManager.server.getPlayerList().getPlayers()) {
            String dim = GameManager.dimName(p.level());
            String mode = p.isCreative() ? "creative" : p.isSpectator() ? "spectator" : GameManager.isOurs(p.level()) ? "adventure" : "survival";
            VIEWERS.add(new Viewer(p.getUUID(), dim, p.getX(), p.getY(), p.getZ(), p.getYRot(), mode));
            VIEWER_IDS.add(p.getUUID());
            GameManager.command("gamemode spectator " + p.getUUID());
            c(String.format(Locale.ROOT, "tp %s %s %s %s", p.getUUID(), f(X0 - 4), f(Y + 2.5), f(Z0 + 6)));
        }
        // aktorzy
        c(String.format(Locale.ROOT, "summon minecraft:item_display %s %s %s {Tags:[\"cin\",\"cin_cam\"],teleport_duration:2}", f(X0 - 4), f(Y + 2.2), f(Z0 + 5.5)));
        c(String.format(Locale.ROOT, "summon minecraft:mannequin %s %s %s {Tags:[\"cin\",\"cin_steve\"],Rotation:[-90f,0f],Invulnerable:1b,NoGravity:1b,hide_description:1b,profile:{name:\"Steve\",texture:\"entity/player/wide/steve\"}}", f(X0), f(Y), f(Z0)));
        c(String.format(Locale.ROOT, "summon minecraft:frog %s %s %s {Tags:[\"cin\",\"cin_frog\"],NoAI:1b,Invulnerable:1b,PersistenceRequired:1b,Rotation:[90f,0f],variant:\"minecraft:temperate\"}", f(X0 + 12.5), f(Y), f(Z0)));
        c(String.format(Locale.ROOT, "summon minecraft:frog %s %s %s {Tags:[\"cin\",\"cin_giant\"],NoAI:1b,Invulnerable:1b,PersistenceRequired:1b,Rotation:[-90f,0f],variant:\"minecraft:warm\",attributes:[{id:\"minecraft:scale\",base:10.0d}]}", f(X0 - 64), f(Y), f(Z0)));
        for (int i = 0; i < FROGS; i++) {
            FROG_DATA[i][0] = Z0 + (RND.nextDouble() * 8 - 4);
            FROG_DATA[i][1] = 0.30 + RND.nextDouble() * 0.07;
            FROG_DATA[i][2] = RND.nextInt(10);
        }
        GameManager.command("title @a times 5 40 10");
        GameManager.command("title @a title {text:\"\"}");
        GameManager.command("title @a subtitle {text:\"...\",color:\"gray\"}");
        t = 0;
        running = true;
    }

    // ---------------- scena ----------------
    private static BlockState b(Block x) { return x.defaultBlockState(); }

    private static void buildStage(ServerLevel l) {
        BuildQueue q = new BuildQueue();
        int x1 = (int) X0 - 75, x2 = (int) X0 + 35;
        q.fill(x1, 98, -10, x2, 99, 10, b(Blocks.DIRT));
        q.fill(x1, 100, -10, x2, 100, 10, b(Blocks.GRASS_BLOCK));
        q.fill(x1, 100, -1, x2, 100, 1, b(Blocks.DIRT_PATH));
        Random r = new Random(77);
        BlockState[] flowers = {b(Blocks.POPPY), b(Blocks.DANDELION), b(Blocks.CORNFLOWER), b(Blocks.OXEYE_DAISY)};
        for (int i = 0; i < 90; i++) {
            int x = x1 + r.nextInt(x2 - x1), z = (r.nextBoolean() ? 1 : -1) * (3 + r.nextInt(7));
            q.set(x, 101, z, r.nextInt(3) == 0 ? flowers[r.nextInt(flowers.length)] : b(Blocks.SHORT_GRASS));
        }
        BlockState leaf = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int x = x1 + 4; x < x2; x += 9) {
            for (int side = -1; side <= 1; side += 2) {
                int z = side * 8;
                for (int y = 101; y < 106; y++) q.set(x, y, z, b(Blocks.OAK_LOG));
                for (int dx = -2; dx <= 2; dx++) for (int dy = 0; dy <= 2; dy++) for (int dz = -2; dz <= 2; dz++)
                    if (dx * dx + dy * dy * 2 + dz * dz <= 5 && !(dx == 0 && dz == 0 && dy == 0)) q.set(x + dx, 105 + dy, z + dz, leaf);
            }
        }
        q.step(l, Integer.MAX_VALUE);
    }

    private static void setPortal(ServerLevel l, boolean on) {
        int px = (int) X0 + 20;
        BlockState frame = on ? b(Blocks.OBSIDIAN) : b(Blocks.AIR);
        for (int z = -2; z <= 2; z++) { l.setBlock(new BlockPos(px, 100, z), on ? frame : b(Blocks.DIRT_PATH), 2); l.setBlock(new BlockPos(px, 106, z), frame, 2); }
        for (int y = 101; y <= 105; y++) { l.setBlock(new BlockPos(px, y, -2), frame, 2); l.setBlock(new BlockPos(px, y, 2), frame, 2); }
        if (!on) for (int z = -2; z <= 2; z++) for (int y = 100; y <= 100; y++) if (Math.abs(z) == 2) l.setBlock(new BlockPos(px, y, z), b(Blocks.GRASS_BLOCK), 2);
        BlockState portal = on ? Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS, Direction.Axis.Z) : b(Blocks.AIR);
        for (int y = 101; y <= 105; y++) for (int z = -1; z <= 1; z++) l.setBlock(new BlockPos(px, y, z), portal, 2);
    }

    // ---------------- tick ----------------
    private static void steve(double x, double y, double z, float yaw, float pitch) {
        c(String.format(Locale.ROOT, "tp @e[tag=cin_steve,limit=1] %s %s %s %s %s", f(x), f(y), f(z), f(yaw), f(pitch)));
    }

    private static void cam(double x, double y, double z, double lx, double ly, double lz) {
        c(String.format(Locale.ROOT, "tp @e[tag=cin_cam,limit=1] %s %s %s facing %s %s %s", f(x), f(y), f(z), f(lx), f(ly), f(lz)));
    }

    private static void sound(String s, double x, double y, double z, double vol, double pitch) {
        c(String.format(Locale.ROOT, "playsound %s master @a %s %s %s %s %s 1", s, f(x), f(y), f(z), f(vol), f(pitch)));
    }

    private static void viewersSound(String s, double pitch) {
        for (Viewer v : VIEWERS) GameManager.command(String.format(Locale.ROOT, "execute as %s at @s run playsound %s master @s ~ ~ ~ 1 %s", v.id(), s, f(pitch)));
    }

    public static void tick() {
        if (!running) return;
        ServerLevel l = GameManager.lobby();
        t++;
        if (t % 20 == 1) for (Viewer v : VIEWERS) GameManager.command("spectate @e[tag=cin_cam,limit=1] " + v.id());

        // --- A: Steve idzie, żabka podskakuje ---
        if (t <= 100) {
            double sx = X0 + 0.11 * t;
            steve(sx, Y, Z0, -90, 0);
            int k = t % 25;
            double hop = k < 10 ? 0.6 * Math.sin(Math.PI * k / 10.0) : 0;
            c(String.format(Locale.ROOT, "tp @e[tag=cin_frog,limit=1] %s %s %s 90 0", f(X0 + 12.5), f(Y + hop), f(Z0)));
            if (k == 0) sound("minecraft:entity.frog.step", X0 + 12.5, Y, Z0, 1, 1.2);
            cam(sx - 4, Y + 2.2, Z0 + 5.5, sx + 2.5, Y + 1, Z0);
        }
        // --- B: Steve patrzy na żabkę ---
        else if (t <= 135) {
            steve(X0 + 11, Y, Z0, -90, 35);
            int k = t % 25;
            double hop = k < 10 ? 0.6 * Math.sin(Math.PI * k / 10.0) : 0;
            c(String.format(Locale.ROOT, "tp @e[tag=cin_frog,limit=1] %s %s %s 90 0", f(X0 + 12.5), f(Y + hop), f(Z0)));
            if (t == 110) sound("minecraft:entity.frog.ambient", X0 + 12.5, Y, Z0, 1, 1.3);
            cam(X0 + 11.8, Y + 1.6, Z0 + 3.5, X0 + 11.8, Y + 0.6, Z0);
        }
        // --- C: skok i przygniecenie ---
        else if (t <= 155) {
            double p = (t - 135) / 20.0;
            steve(X0 + 11 + 1.4 * p, Y + 1.6 * Math.sin(Math.PI * p), Z0, -90, 20);
            if (t == 155) {
                c("kill @e[tag=cin_frog]");
                c(String.format(Locale.ROOT, "summon minecraft:block_display %s %s %s {Tags:[\"cin\"],block_state:{Name:\"minecraft:lime_concrete\"},transformation:{translation:[-0.45f,0f,-0.45f],left_rotation:[0f,0f,0f,1f],scale:[0.9f,0.05f,0.9f],right_rotation:[0f,0f,0f,1f]}}", f(X0 + 12.6), f(Y + 0.01), f(Z0)));
                c(String.format(Locale.ROOT, "particle minecraft:item_slime %s %s %s 0.4 0.2 0.4 0.1 30 force", f(X0 + 12.5), f(Y + 0.2), f(Z0)));
                sound("minecraft:entity.slime.squish", X0 + 12.5, Y, Z0, 1.5, 1.4);
            }
            cam(X0 + 11.8, Y + 1.6, Z0 + 3.5, X0 + 12.2, Y + 0.6, Z0);
        }
        // --- D: pojawia się portal ---
        else if (t <= 200) {
            steve(X0 + 12.4, Y, Z0, -90, t < 175 ? 45 : -5);
            if (t == 175) {
                setPortal(l, true);
                c(String.format(Locale.ROOT, "particle minecraft:portal %s %s %s 0.5 1.5 1.5 1 300 force", f(X0 + 20.5), f(Y + 2.5), f(Z0)));
                c(String.format(Locale.ROOT, "particle minecraft:end_rod %s %s %s 0.3 1.5 1.5 0.2 120 force", f(X0 + 20.5), f(Y + 2.5), f(Z0)));
                sound("minecraft:block.portal.trigger", X0 + 20, Y + 2, Z0, 2, 1.2);
            }
            if (t < 175) cam(X0 + 11.8, Y + 1.6, Z0 + 3.5, X0 + 12.6, Y + 0.3, Z0);
            else cam(X0 + 8, Y + 3, Z0 + 7, X0 + 18, Y + 2, Z0);
        }
        // --- E: Steve podchodzi do portalu ---
        else if (t <= 260) {
            double sx = X0 + 12.4 + (t - 200) * 0.085;
            steve(sx, Y, Z0, -90, -10);
            cam(sx - 4.5, Y + 2, Z0 + 3, X0 + 20.5, Y + 2.2, Z0);
            if (t == 240) sound("minecraft:block.portal.ambient", X0 + 20, Y + 2, Z0, 2, 0.8);
        }
        // --- F/G/H: 25 żab wyskakuje, Steve ucieka ---
        else if (t <= 475) {
            double sx;
            if (t < 290) {
                sx = X0 + 17.5;
                steve(sx, Y, Z0, t < 284 ? -90 : 90, t < 284 ? -10 : 0);
                if (t == 284) sound("minecraft:entity.player.hurt", sx, Y, Z0, 1, 1.4);
            } else {
                sx = Math.max(X0 - 54, X0 + 17.5 - (t - 290) * 0.40);
                double bob = Math.abs(Math.sin((t - 290) * 0.6)) * 0.15;
                steve(sx, Y + bob, Z0, 90, 0);
            }
            for (int i = 0; i < FROGS; i++) {
                int spawn = 270 + i * 2;
                if (t == spawn) {
                    String[] var = {"minecraft:temperate", "minecraft:warm", "minecraft:cold"};
                    c(String.format(Locale.ROOT, "summon minecraft:frog %s %s %s {Tags:[\"cin\",\"cin_f%d\"],NoAI:1b,Invulnerable:1b,PersistenceRequired:1b,Rotation:[90f,0f],variant:\"%s\"}",
                            f(X0 + 18.6), f(Y + 1), f(Z0 + (RND.nextDouble() - 0.5) * 2), i, var[i % 3]));
                    if (i % 3 == 0) sound("minecraft:entity.frog.long_jump", X0 + 19, Y + 1, Z0, 1.5, 1);
                }
                if (t > spawn) {
                    int age = t - spawn;
                    double fx = Math.max(X0 - 49 + (i % 5), X0 + 18.6 - FROG_DATA[i][1] * age);
                    double lane = Z0 + (FROG_DATA[i][0] - Z0) * Math.min(1.0, age / 30.0);
                    double hop = 0.8 * Math.abs(Math.sin(Math.PI * (age + FROG_DATA[i][2]) / 10.0));
                    c(String.format(Locale.ROOT, "tp @e[tag=cin_f%d,limit=1] %s %s %s 90 0", i, f(fx), f(Y + hop), f(lane)));
                }
            }
            if (t < 290) cam(X0 + 13, Y + 2.5, Z0 + 6, X0 + 18.5, Y + 1.5, Z0);
            else if (t < 420) cam(sx + 7, Y + 3.5, Z0 + 6, sx - 2, Y + 1, Z0);
            else cam(sx + 9, Y + 4, Z0 + 7, X0 - 62, Y + 3, Z0);
            if (t % 30 == 0) sound("minecraft:entity.frog.ambient", sx + 5, Y, Z0, 1.5, 0.9 + RND.nextDouble() * 0.4);
        }
        // --- I: wielka żaba ---
        else if (t <= 500) {
            steve(X0 - 54, Y, Z0, 90, -40);
            if (t == 480) sound("minecraft:entity.frog.ambient", X0 - 62, Y + 3, Z0, 3, 0.5);
            cam(X0 - 46, Y + 2.5, Z0 + 8, X0 - 60, Y + 3.5, Z0);
        }
        // --- J: połknięcie ---
        else if (t <= 528) {
            double p = Math.min(1.0, (t - 500) / 25.0);
            steve(X0 - 54 - 6.5 * p, Y + 3.2 * p, Z0, 90, -20);
            if (t == 500) sound("minecraft:entity.frog.eat", X0 - 60, Y + 3, Z0, 3, 0.5);
            if (t == 525) {
                c("kill @e[tag=cin_steve]");
                c(String.format(Locale.ROOT, "particle minecraft:poof %s %s %s 0.5 0.5 0.5 0.05 30 force", f(X0 - 60.5), f(Y + 3.2), f(Z0)));
                sound("minecraft:entity.player.burp", X0 - 61, Y + 3, Z0, 3, 0.6);
            }
            cam(X0 - 48, Y + 3, Z0 + 6, X0 - 60, Y + 3.5, Z0);
        }
        // --- K: ciemność + napis ---
        else if (t <= END) {
            if (t == 530) {
                for (Viewer v : VIEWERS) {
                    GameManager.command("effect give " + v.id() + " minecraft:blindness 7 0 true");
                    GameManager.command("effect give " + v.id() + " minecraft:darkness 7 0 true");
                }
                GameManager.command("title @a times 20 100 20");
                GameManager.command("title @a subtitle {text:\"COMING SOON.....\",color:\"gray\",bold:1b}");
                GameManager.command("title @a title {text:\"FROG UPDATE\",color:\"green\",bold:1b}");
                viewersSound("minecraft:entity.frog.ambient", 0.5);
            }
            if (t == 580) viewersSound("minecraft:entity.frog.ambient", 0.6);
            cam(X0 - 48, Y + 3, Z0 + 6, X0 - 60, Y + 3.5, Z0);
        } else {
            stop();
        }
    }

    // ---------------- koniec ----------------
    public static void stop() {
        if (!running) return;
        running = false;
        ServerLevel l = GameManager.lobby();
        c("kill @e[tag=cin]");
        if (l != null) setPortal(l, false);
        for (Viewer v : VIEWERS) {
            ServerPlayer p = GameManager.player(v.id());
            if (p == null) continue;
            GameManager.command("effect clear " + v.id() + " minecraft:blindness");
            GameManager.command("effect clear " + v.id() + " minecraft:darkness");
            GameManager.command("gamemode " + v.mode() + " " + v.id());
            GameManager.command(String.format(Locale.ROOT, "execute in %s run tp %s %s %s %s %s 0", v.dim(), v.id(), f(v.x()), f(v.y()), f(v.z()), f(v.yaw())));
        }
        VIEWERS.clear();
        VIEWER_IDS.clear();
        c(String.format(Locale.ROOT, "forceload remove %d -24 %d 24", (int) X0 - 90, (int) X0 + 40));
    }

    public static void playerLeft(UUID id) {
        VIEWER_IDS.remove(id);
        VIEWERS.removeIf(v -> v.id().equals(id));
    }
}
