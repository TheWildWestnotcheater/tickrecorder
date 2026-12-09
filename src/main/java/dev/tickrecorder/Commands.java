package dev.tickrecorder;

/** Chat output of the /tickrec commands. */
final class Commands {
    private Commands() {}

    static int say(String msg) {
        Mc.chat(msg);
        TickRecorderClient.LOG.info("[TickRecorder] {}", msg);
        return 1;
    }

    static int help() {
        Mc.chat("TickRecorder " + TickRecorderClient.VERSION + " - records how you play, tick by tick:");
        Mc.chat("  /tickrec start  - start recording (keeps going until you stop it, also after rejoining)");
        Mc.chat("  /tickrec stop  - stop and save");
        Mc.chat("  /tickrec status  - is it recording, and for how long");
        Mc.chat("  /tickrec task <name>  - label what you are doing, e.g. /tickrec task lectern");
        Mc.chat("  /tickrec task  - clear the label");
        Mc.chat("  /tickrec folder  - open the folder with your recordings");
        return 1;
    }

    static int folder() {
        java.nio.file.Path dir = Recorder.folder();
        try {
            java.nio.file.Files.createDirectories(dir);
        } catch (java.io.IOException | RuntimeException ignored) {
            // shown below anyway
        }
        boolean opened = Mc.openFolder(dir);
        return say((opened ? "Opened " : "Your recordings are in ") + dir.toAbsolutePath());
    }
}
