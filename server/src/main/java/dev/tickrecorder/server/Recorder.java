package dev.tickrecorder.server;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Writes one CSV line per server tick for every online player between /record start and /record stop.
 * Same columns as the client mod, so both kinds of recordings can be read the same way. Columns the server
 * cannot know stay empty (mouse_x, mouse_y, focus; mouse_step in the header). Two columns are added at the end:
 * <pre>
 * t                      ms since start
 * q                      always m (a human is playing)
 * yaw, pitch             view direction (degrees), as last sent by the player's game
 * x, y, z                position
 * on_ground              1 = standing on the ground
 * keys                   bit mask W=1 A=2 S=4 D=8 sprint=16 sneak=32 jump=64 left=128 right=256
 *                        (W..jump as sent by the game; left/right only in the tick something was hit or used)
 * slot                   selected hotbar slot
 * slot_change            s = the slot changed in this tick (the server cannot tell key from mouse wheel)
 * click                  L / R (the tick an attack/swing or a use arrived)
 * target, target_id      what is under the crosshair, worked out on the server: B = block, E = entity, M = nothing
 * screen                 open container menu (class name, e.g. ChestMenu, LecternMenu), empty otherwise
 * mouse_x, mouse_y       always empty (only the game knows the cursor)
 * screen_click           m0 = left / m1 = right click in a menu
 * task                   label set with /record task
 * target_x/y/z, target_r centre of the target under the crosshair and its radius in blocks
 * focus                  always empty (only the game knows if its window is active)
 * menu_slot              s&lt;n&gt; = slot n clicked in a menu, b&lt;n&gt; = menu button n (e.g. lectern page)
 * ping                   the player's ping in ms (timing of all inputs is late by about half of it)
 * </pre>
 * Nothing else is recorded: no chat, no commands, no IP address, no Minecraft name.
 */
public final class Recorder {
    private Recorder() {}

    static final String FOLDER = "tickrecordings";
    static final String VERSION = "1.4.0";

    private static final class Session {
        final Path file;
        final BufferedWriter out;
        final long startMs = System.currentTimeMillis();
        long lines;
        int lastSlot = -1;
        boolean attack, use, swing;
        String screenClick = "", menuSlot = "";

        Session(Path file, BufferedWriter out) {
            this.file = file;
            this.out = out;
        }
    }

    private static MinecraftServer server;
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Map<UUID, String> TASKS = new HashMap<>();

    static Path folder() {
        return FabricLoader.getInstance().getGameDir().resolve(FOLDER);
    }

    static void serverStarted(MinecraftServer s) {
        server = s;
    }

    static boolean recording(ServerPlayer p) {
        return SESSIONS.containsKey(p.getUUID());
    }

    static String file(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        return s == null ? "" : s.file.getFileName().toString();
    }

    static double minutes(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        return s == null ? 0 : s.lines / 1200.0;
    }

    static String task(ServerPlayer p) {
        return TASKS.getOrDefault(p.getUUID(), "");
    }

    static String setTask(ServerPlayer p, String t) {
        String task = t == null ? "" : t.replaceAll("[,\\n\\r]", " ").trim();
        if (task.length() > 40) task = task.substring(0, 40);
        if (task.isEmpty()) TASKS.remove(p.getUUID());
        else TASKS.put(p.getUUID(), task);
        return task;
    }

    // ================================================================== start / stop
    /** Opens a new file for the player. Returns null or an error text. */
    static String start(ServerPlayer p) {
        if (SESSIONS.containsKey(p.getUUID())) return null;
        try {
            Path dir = folder();
            Files.createDirectories(dir);
            String id = Participants.id(p.getUUID());
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            Path file = dir.resolve("recording_" + stamp + "_" + id + ".csv");
            BufferedWriter out = Files.newBufferedWriter(file, StandardCharsets.UTF_8);
            out.write(String.format(Locale.ROOT,
                    "# tickrecorder 2;source=server;version=%s;minecraft=26.3;start=%s;mouse_step=;participant=%s%n",
                    VERSION, stamp, id));
            out.write("t,q,yaw,pitch,x,y,z,on_ground,keys,slot,slot_change,click,target,target_id,screen,mouse_x,mouse_y,"
                    + "screen_click,task,target_x,target_y,target_z,target_r,focus,menu_slot,ping\n");
            SESSIONS.put(p.getUUID(), new Session(file, out));
            TickRecorderServer.LOG.info("[TickRecorder] recording {} -> {}", id, file.getFileName());
            return null;
        } catch (IOException | RuntimeException e) {
            TickRecorderServer.LOG.error("[TickRecorder] could not start recording", e);
            return "Could not start recording: " + e.getMessage();
        }
    }

    static void stop(UUID uuid) {
        Session s = SESSIONS.remove(uuid);
        if (s == null) return;
        try {
            s.out.close();
        } catch (IOException ignored) {
            // nothing left to save
        }
    }

    static void stopAll() {
        for (UUID uuid : new ArrayList<>(SESSIONS.keySet())) stop(uuid);
    }

    /** Deletes every recording of this player. Returns how many files were deleted. */
    static int deleteAll(UUID uuid) {
        stop(uuid);
        TASKS.remove(uuid);
        String id = Participants.existingId(uuid);
        int n = 0;
        if (id != null) {
            List<Path> mine = new ArrayList<>();
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(folder(), "recording_*_" + id + ".csv")) {
                for (Path f : ds) mine.add(f);
            } catch (IOException | RuntimeException e) {
                TickRecorderServer.LOG.error("[TickRecorder] could not list recordings", e);
            }
            for (Path f : mine) {
                try {
                    Files.deleteIfExists(f);
                    n++;
                } catch (IOException e) {
                    TickRecorderServer.LOG.error("[TickRecorder] could not delete {}", f, e);
                }
            }
        }
        Participants.forget(uuid);
        return n;
    }

    // ================================================================== events from the game
    private static Session session(ServerPlayer p) {
        if (p == null || server == null || !server.isSameThread()) return null;
        return SESSIONS.get(p.getUUID());
    }

    public static void onSwing(ServerPlayer p) {
        Session s = session(p);
        if (s != null) s.swing = true;
    }

    static void onAttack(ServerPlayer p) {
        Session s = session(p);
        if (s != null) s.attack = true;
    }

    static void onUse(ServerPlayer p) {
        Session s = session(p);
        if (s != null) s.use = true;
    }

    public static void onMenuClick(ServerPlayer p, int slot, int button) {
        Session s = session(p);
        if (s == null) return;
        s.menuSlot = "s" + slot;
        s.screenClick = button == 1 ? "m1" : "m0";
    }

    public static void onMenuButton(ServerPlayer p, int button) {
        Session s = session(p);
        if (s == null) return;
        s.menuSlot = "b" + button;
        s.screenClick = "m0";
    }

    // ================================================================== tick
    /** End of every server tick. */
    static void tick(MinecraftServer srv) {
        if (SESSIONS.isEmpty()) return;
        for (Map.Entry<UUID, Session> e : new ArrayList<>(SESSIONS.entrySet())) {
            ServerPlayer p = srv.getPlayerList().getPlayer(e.getKey());
            if (p == null) {
                stop(e.getKey());
                continue;
            }
            Session s = e.getValue();
            try {
                write(p, s);
            } catch (IOException | RuntimeException ex) {
                TickRecorderServer.LOG.error("[TickRecorder] writing failed - stopping this recording", ex);
                stop(e.getKey());
            }
        }
    }

    private static void write(ServerPlayer p, Session s) throws IOException {
        Input in = p.getLastClientInput();
        boolean left = s.attack || s.swing;
        int keys = (in.forward() ? 1 : 0) | (in.left() ? 2 : 0) | (in.backward() ? 4 : 0) | (in.right() ? 8 : 0)
                | (in.sprint() || p.isSprinting() ? 16 : 0) | (in.shift() ? 32 : 0) | (in.jump() ? 64 : 0)
                | (left ? 128 : 0) | (s.use ? 256 : 0);
        String click = s.use ? "R" : (left ? "L" : "");

        int slot = p.getInventory().getSelectedSlot();
        String slotChange = s.lastSlot >= 0 && slot != s.lastSlot ? "s" : "";
        s.lastSlot = slot;

        String target = "M", targetId = "", tm = ",,,";
        HitResult hr = pick(p);
        if (hr instanceof EntityHitResult eh) {
            target = "E";
            targetId = eh.getEntity().getClass().getSimpleName();
            AABB bb = eh.getEntity().getBoundingBox();
            tm = String.format(Locale.ROOT, "%.3f,%.3f,%.3f,%.2f", (bb.minX + bb.maxX) / 2, (bb.minY + bb.maxY) / 2,
                    (bb.minZ + bb.maxZ) / 2, Math.max(0.15, (bb.maxX - bb.minX) / 2));
        } else if (hr instanceof BlockHitResult b && hr.getType() == HitResult.Type.BLOCK) {
            target = "B";
            BlockPos bp = b.getBlockPos();
            targetId = String.valueOf(BuiltInRegistries.BLOCK.getKey(p.level().getBlockState(bp).getBlock()))
                    .replace("minecraft:", "");
            tm = String.format(Locale.ROOT, "%.3f,%.3f,%.3f,0.50", bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5);
        }

        String screen = p.containerMenu != null && p.containerMenu != p.inventoryMenu
                ? p.containerMenu.getClass().getSimpleName() : "";

        s.out.write(String.format(Locale.ROOT,
                "%d,m,%.4f,%.4f,%.3f,%.3f,%.3f,%d,%d,%d,%s,%s,%s,%s,%s,,,%s,%s,%s,,%s,%d%n",
                System.currentTimeMillis() - s.startMs, p.getYRot(), p.getXRot(), p.getX(), p.getY(), p.getZ(),
                p.onGround() ? 1 : 0, keys, slot, slotChange, click, target, targetId, screen,
                s.screenClick, TASKS.getOrDefault(p.getUUID(), ""), tm, s.menuSlot, p.connection.latency()));
        s.lines++;
        if (s.lines % 100 == 0) s.out.flush();
        s.attack = s.use = s.swing = false;
        s.screenClick = "";
        s.menuSlot = "";
    }

    /** What is under the player's crosshair, the same way the game works it out. */
    private static HitResult pick(ServerPlayer p) {
        double blockRange = p.blockInteractionRange();
        double entityRange = p.entityInteractionRange();
        HitResult block = p.pick(blockRange, 1.0f, false);
        Vec3 eye = p.getEyePosition(1.0f);
        Vec3 view = p.getViewVector(1.0f);
        double max = Math.max(blockRange, entityRange);
        double blockDist = block != null && block.getType() != HitResult.Type.MISS
                ? eye.distanceToSqr(block.getLocation()) : max * max;
        Vec3 end = eye.add(view.scale(entityRange));
        AABB box = p.getBoundingBox().expandTowards(view.scale(entityRange)).inflate(1.0);
        EntityHitResult eh = ProjectileUtil.getEntityHitResult(p, eye, end, box,
                e -> !e.isSpectator() && e.isPickable(), Math.min(blockDist, entityRange * entityRange));
        if (eh != null && eye.distanceToSqr(eh.getLocation()) <= entityRange * entityRange) return eh;
        return block;
    }
}
