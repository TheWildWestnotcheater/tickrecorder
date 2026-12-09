package dev.tickrecorder;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Writes one CSV line per client tick while recording. Columns:
 * <pre>
 * t                      ms since start
 * q                      always m (a human is playing)
 * yaw, pitch             view direction (degrees)
 * x, y, z                position
 * on_ground              1 = standing on the ground
 * keys                   bit mask W=1 A=2 S=4 D=8 sprint=16 sneak=32 jump=64 left=128 right=256
 * slot                   selected hotbar slot
 * slot_change            t = number key, r = mouse wheel (only in the tick of the change)
 * click                  L / R (the tick a mouse button was pressed)
 * target, target_id      what is under the crosshair: B = block, E = entity, M = nothing; and its name
 * screen                 open menu (class name), empty in the game
 * mouse_x, mouse_y       mouse cursor inside a menu (window pixels)
 * screen_click           click inside a menu (m0 = left, m1 = right)
 * task                   label set with /tickrec task
 * target_x/y/z, target_r centre of the target under the crosshair and its radius in blocks
 * focus                  1 = Minecraft is the active window
 * </pre>
 * Nothing outside Minecraft is recorded: no chat text, no keys typed into other programs, no screen,
 * and not your Minecraft name (a random participant ID is used instead).
 */
final class Recorder {
    private Recorder() {}

    static final String FOLDER = "tickrecordings";

    private static BufferedWriter out;
    private static Path file;
    private static long startMs, lines;
    /** The player wants to record. Survives leaving a world: a new file starts automatically on the next join. */
    private static boolean armed;
    private static String task = "";
    private static boolean wasAttack, wasUse, wasMouse0, wasMouse1;
    private static int lastSlot = -1;
    private static int unfocused;
    private static boolean warnedUnfocused;
    private static boolean hookAdded;

    static Path folder() {
        return FabricLoader.getInstance().getGameDir().resolve(FOLDER);
    }

    static boolean recording() {
        return out != null;
    }

    // ================================================================== commands
    static synchronized String start() {
        armed = true;
        if (out != null) return "Already recording: " + file.getFileName();
        String e = open();
        return e != null ? e : "Recording started: " + file.getFileName()
                + ". Just play normally. Stop with /tickrec stop";
    }

    static synchronized String stop() {
        boolean wasArmed = armed;
        armed = false;
        if (out == null) return wasArmed ? "Recording stopped." : "Not recording.";
        return close();
    }

    static synchronized String status() {
        if (out == null) {
            return armed ? "Waiting for a world - recording starts as soon as you join."
                    : "Not recording. Start with /tickrec start";
        }
        return String.format(Locale.ROOT, "Recording: %s, %.1f min%s", file.getFileName(), lines / 1200.0,
                task.isEmpty() ? "" : ", task '" + task + "'");
    }

    static synchronized String task(String t) {
        task = t == null ? "" : t.replaceAll("[,\\n\\r]", " ").trim();
        if (task.length() > 40) task = task.substring(0, 40);
        return task.isEmpty() ? "Task cleared." : "Task set to '" + task + "'.";
    }

    // ================================================================== file
    private static String open() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return "Join a world first - recording starts automatically then.";
        try {
            Path dir = folder();
            Files.createDirectories(dir);
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            String person = participantId(dir);
            file = dir.resolve("recording_" + stamp + "_" + person + ".csv");
            out = Files.newBufferedWriter(file, StandardCharsets.UTF_8);
            startMs = System.currentTimeMillis();
            lines = 0;
            lastSlot = -1;
            unfocused = 0;
            warnedUnfocused = false;
            out.write(String.format(Locale.ROOT,
                    "# tickrecorder 2;version=%s;minecraft=%s;start=%s;mouse_step=%.6f;participant=%s%n",
                    TickRecorderClient.VERSION, Mc.MC, stamp, mouseStep(), person));
            out.write("t,q,yaw,pitch,x,y,z,on_ground,keys,slot,slot_change,click,target,target_id,screen,mouse_x,mouse_y,screen_click,task,target_x,target_y,target_z,target_r,focus\n");
            if (!hookAdded) {
                hookAdded = true;
                Runtime.getRuntime().addShutdownHook(new Thread(Recorder::closeQuietly, "tickrecorder-close"));
            }
            return null;
        } catch (IOException | RuntimeException e) {
            out = null;
            TickRecorderClient.LOG.error("[TickRecorder] could not start", e);
            return "Could not start recording: " + e;
        }
    }

    private static String close() {
        String n = file.getFileName().toString();
        long count = lines;
        closeQuietly();
        return String.format(Locale.ROOT, "Recording saved: %s/%s (%.1f min). Open the folder with /tickrec folder to send it.", FOLDER, n, count / 1200.0);
    }

    private static synchronized void closeQuietly() {
        if (out == null) return;
        try {
            out.close();
        } catch (IOException ignored) {
            // nothing to save
        }
        out = null;
    }

    /**
     * A random ID instead of your Minecraft name, so your recordings can be grouped without saying who you are.
     * It is made once and kept in tickrecordings/participant_id.txt. Delete that file to get a new one.
     */
    private static String participantId(Path dir) {
        Path f = dir.resolve("participant_id.txt");
        try {
            if (Files.exists(f)) {
                String id = Files.readString(f, StandardCharsets.UTF_8).trim().replaceAll("[^A-Za-z0-9]", "");
                if (!id.isEmpty()) return id.length() > 16 ? id.substring(0, 16) : id;
            }
            String id = String.format(Locale.ROOT, "%08x", new java.security.SecureRandom().nextInt());
            Files.writeString(f, id + System.lineSeparator(), StandardCharsets.UTF_8);
            return id;
        } catch (IOException | RuntimeException e) {
            return "anonymous";
        }
    }

    /** Degrees per mouse count at the player's sensitivity (same formula Minecraft uses). */
    static double mouseStep() {
        double s = 0.5;
        try {
            Double v = Minecraft.getInstance().options.sensitivity().get();
            if (v != null && Double.isFinite(v)) s = v;
        } catch (RuntimeException e) {
            // options not loaded yet: default sensitivity
        }
        double f = s * 0.6 + 0.2;
        return f * f * f * 8.0 * 0.15;
    }

    // ================================================================== tick
    /** Every client tick (end of tick). */
    static synchronized void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (out == null) {
            if (armed && p != null && mc.level != null) {
                String e = open();
                Mc.chat(e != null ? e : "Recording continues in a new file: " + file.getFileName());
            }
            return;
        }
        if (p == null || mc.level == null) {
            // left the world: save this file; a new one starts on the next join while armed
            TickRecorderClient.LOG.info("[TickRecorder] {}", close());
            return;
        }
        try {
            var o = mc.options;
            boolean attack = Mc.down(o.keyAttack), use = Mc.down(o.keyUse);
            int keys = (Mc.down(o.keyUp) ? 1 : 0) | (Mc.down(o.keyLeft) ? 2 : 0) | (Mc.down(o.keyDown) ? 4 : 0)
                    | (Mc.down(o.keyRight) ? 8 : 0) | (Mc.down(o.keySprint) || p.isSprinting() ? 16 : 0)
                    | (Mc.down(o.keyShift) ? 32 : 0) | (Mc.down(o.keyJump) ? 64 : 0) | (attack ? 128 : 0)
                    | (use ? 256 : 0);
            boolean focus = Mc.focused();
            unfocused = focus ? 0 : unfocused + 1;
            if (unfocused == 200 && !warnedUnfocused) {
                warnedUnfocused = true;
                Mc.chat("Minecraft is not the active window - that part does not count. Keep Minecraft in front while recording.");
            }
            String click = attack && !wasAttack ? "L" : (use && !wasUse ? "R" : "");
            wasAttack = attack;
            wasUse = use;
            int slot = p.getInventory().getSelectedSlot();
            String slotKind = "";
            if (lastSlot >= 0 && slot != lastSlot) slotKind = Mc.hotbarDown(slot) ? "t" : "r";
            lastSlot = slot;
            String target = "", targetId = "", tm = ",,,";
            HitResult hr = mc.hitResult;
            if (hr != null) {
                if (hr instanceof BlockHitResult b && hr.getType() == HitResult.Type.BLOCK) {
                    target = "B";
                    BlockPos bp = b.getBlockPos();
                    targetId = String.valueOf(BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(bp).getBlock()))
                            .replace("minecraft:", "");
                    tm = String.format(Locale.ROOT, "%.3f,%.3f,%.3f,0.50", bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5);
                } else if (hr instanceof EntityHitResult eh) {
                    target = "E";
                    targetId = eh.getEntity().getClass().getSimpleName();
                    var bb = eh.getEntity().getBoundingBox();
                    tm = String.format(Locale.ROOT, "%.3f,%.3f,%.3f,%.2f", (bb.minX + bb.maxX) / 2, (bb.minY + bb.maxY) / 2,
                            (bb.minZ + bb.maxZ) / 2, Math.max(0.15, (bb.maxX - bb.minX) / 2));
                } else {
                    target = "M";
                }
            }
            Object screen = Mc.screen();
            String screenName = screen == null ? "" : screen.getClass().getSimpleName();
            String mx = "", my = "", sclick = "";
            if (screen != null) {
                double[] m = Mc.mouse();
                if (m != null) {
                    mx = String.format(Locale.ROOT, "%.1f", m[0]);
                    my = String.format(Locale.ROOT, "%.1f", m[1]);
                }
                boolean b0 = Mc.mouseButton(0), b1 = Mc.mouseButton(1);
                if (b0 && !wasMouse0) sclick = "m0";
                else if (b1 && !wasMouse1) sclick = "m1";
                wasMouse0 = b0;
                wasMouse1 = b1;
            } else {
                wasMouse0 = wasMouse1 = false;
            }
            out.write(String.format(Locale.ROOT, "%d,m,%.4f,%.4f,%.3f,%.3f,%.3f,%d,%d,%d,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%d%n",
                    System.currentTimeMillis() - startMs, p.getYRot(), p.getXRot(), p.getX(), p.getY(), p.getZ(),
                    p.onGround() ? 1 : 0, keys, slot, slotKind, click, target, targetId, screenName, mx, my, sclick,
                    task, tm, focus ? 1 : 0));
            lines++;
            if (lines % 100 == 0) out.flush();
        } catch (IOException | RuntimeException e) {
            TickRecorderClient.LOG.error("[TickRecorder] writing failed - stopping", e);
            armed = false;
            Mc.chat("Recording stopped because of an error: " + e + " - " + close());
        }
    }
}
