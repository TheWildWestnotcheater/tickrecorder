package dev.tickrecorder.server;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Who agreed to be recorded, and the random ID their recordings are saved under.
 * Kept in tickrecordings/participants.csv (uuid,id,consent). This is the only place where the random ID
 * is linked to a player. It stays on the server and is needed to delete someone's recordings on request.
 * Only share the recording_*.csv files, never this file.
 */
final class Participants {
    private Participants() {}

    private record Entry(String id, boolean consent) {}

    private static final Map<UUID, Entry> ENTRIES = new LinkedHashMap<>();
    private static final SecureRandom RANDOM = new SecureRandom();

    static Path file() {
        return Recorder.folder().resolve("participants.csv");
    }

    static synchronized void load() {
        ENTRIES.clear();
        Path f = file();
        if (!Files.exists(f)) return;
        try {
            for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] p = line.trim().split(",");
                if (p.length < 3) continue;
                try {
                    ENTRIES.put(UUID.fromString(p[0]), new Entry(p[1], "1".equals(p[2])));
                } catch (IllegalArgumentException ignored) {
                    // broken line
                }
            }
        } catch (IOException e) {
            TickRecorderServer.LOG.error("[TickRecorder] could not read {}", f, e);
        }
    }

    private static void save() {
        Path f = file();
        List<String> lines = new ArrayList<>();
        lines.add("# uuid,id,consent - links the random IDs to players. Keep this file private, never share it.");
        ENTRIES.forEach((uuid, e) -> lines.add(uuid + "," + e.id() + "," + (e.consent() ? 1 : 0)));
        try {
            Files.createDirectories(f.getParent());
            Files.write(f, lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            TickRecorderServer.LOG.error("[TickRecorder] could not save {}", f, e);
        }
    }

    static synchronized boolean consent(UUID uuid) {
        Entry e = ENTRIES.get(uuid);
        return e != null && e.consent();
    }

    /** The player's random ID; made the first time it is needed. */
    static synchronized String id(UUID uuid) {
        Entry e = ENTRIES.get(uuid);
        if (e != null) return e.id();
        String id;
        do {
            id = String.format(Locale.ROOT, "%08x", RANDOM.nextInt());
        } while (idTaken(id));
        ENTRIES.put(uuid, new Entry(id, false));
        save();
        return id;
    }

    private static boolean idTaken(String id) {
        for (Entry e : ENTRIES.values()) if (e.id().equals(id)) return true;
        return false;
    }

    static synchronized void setConsent(UUID uuid, boolean consent) {
        String id = id(uuid);
        ENTRIES.put(uuid, new Entry(id, consent));
        save();
    }

    /** Forget the player completely (after their recordings were deleted). */
    static synchronized void forget(UUID uuid) {
        if (ENTRIES.remove(uuid) != null) save();
    }

    static synchronized String existingId(UUID uuid) {
        Entry e = ENTRIES.get(uuid);
        return e == null ? null : e.id();
    }
}
