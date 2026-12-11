package dev.tickrecorder.server;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;

/**
 * Server-side TickRecorder. Players install nothing. A player is recorded only between /record start and
 * /record stop; leaving the server also stops it. Nothing is recorded for players who never type /record start.
 */
public class TickRecorderServer implements ModInitializer {
    static final Logger LOG = LoggerFactory.getLogger("tickrecorder_server");
    static final String LINK = "https://github.com/TheWildWestnotcheater/tickrecorder";

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            Recorder.serverStarted(server);
            Participants.load();
            checkMixins();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> Recorder.stopAll());
        ServerTickEvents.END_SERVER_TICK.register(Recorder::tick);

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> Recorder.stop(handler.player.getUUID()));

        AttackBlockCallback.EVENT.register((player, level, hand, pos, dir) -> {
            if (player instanceof ServerPlayer sp) Recorder.onAttack(sp);
            return InteractionResult.PASS;
        });
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (player instanceof ServerPlayer sp) Recorder.onAttack(sp);
            return InteractionResult.PASS;
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (player instanceof ServerPlayer sp) Recorder.onUse(sp);
            return InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (player instanceof ServerPlayer sp) Recorder.onUse(sp);
            return InteractionResult.PASS;
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (player instanceof ServerPlayer sp) Recorder.onUse(sp);
            return InteractionResult.PASS;
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("record")
                        .executes(TickRecorderServer::info)
                        .then(Commands.literal("info").executes(TickRecorderServer::info))
                        .then(Commands.literal("start").executes(TickRecorderServer::start))
                        .then(Commands.literal("stop").executes(TickRecorderServer::stop))
                        .then(Commands.literal("status").executes(TickRecorderServer::status))
                        .then(Commands.literal("delete").executes(TickRecorderServer::delete))
                        .then(Commands.literal("task")
                                .executes(ctx -> task(ctx, ""))
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .executes(ctx -> task(ctx, StringArgumentType.getString(ctx, "name")))))));

        LOG.info("[TickRecorder] server mod {} loaded", Recorder.VERSION);
    }

    /** Loads the packet listener once at start, so a mixin that does not fit shows up now and not when someone joins. */
    private static void checkMixins() {
        try {
            Class.forName("net.minecraft.server.network.ServerGamePacketListenerImpl", false,
                    TickRecorderServer.class.getClassLoader());
            LOG.info("[TickRecorder] server mod ready (mixins applied)");
        } catch (Throwable t) {
            LOG.error("[TickRecorder] MIXINS FAILED - clicks into the air and menu clicks will not be recorded", t);
        }
    }

    // ================================================================== commands
    private static int info(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        say(src, "/record start - start recording | /record stop - stop (leaving the server stops it too)");
        say(src, "/record task <name> - label what you are doing | /record status | /record delete - delete your recordings");
        say(src, "Records 20 times per second: position, where you look, W/A/S/D, sprint, sneak, jump, clicks,");
        say(src, "hotbar slot, what is under your crosshair, open chests/menus and clicks in them, your ping.");
        say(src, "NOT recorded: chat, commands, your name, your IP. Files use a random ID. Used to train an AI.");
        say(src, "Code: " + LINK);
        return 1;
    }

    private static int start(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        if (Recorder.recording(p)) {
            say(ctx.getSource(), "Already recording. Stop with /record stop");
            return 1;
        }
        String e = Recorder.start(p);
        if (e != null) {
            say(ctx.getSource(), e);
            return 0;
        }
        say(ctx.getSource(), "Recording started. Stop with /record stop (leaving the server stops it too).");
        return 1;
    }

    private static int stop(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        if (!Recorder.recording(p)) {
            say(ctx.getSource(), "Not recording. Start with /record start");
            return 1;
        }
        double min = Recorder.minutes(p);
        Recorder.stop(p.getUUID());
        say(ctx.getSource(), String.format(Locale.ROOT, "Recording stopped and saved (%.1f min).", min));
        return 1;
    }

    private static int status(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        if (!Recorder.recording(p)) {
            say(ctx.getSource(), "Not recording you. Start with /record start");
            return 1;
        }
        String task = Recorder.task(p);
        say(ctx.getSource(), String.format(Locale.ROOT, "Recording you: %s, %.1f min%s", Recorder.file(p),
                Recorder.minutes(p), task.isEmpty() ? "" : ", task '" + task + "'"));
        return 1;
    }

    private static int task(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        String t = Recorder.setTask(p, name);
        say(ctx.getSource(), t.isEmpty() ? "Task cleared." : "Task set to '" + t + "'.");
        return 1;
    }

    private static int delete(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        int n = Recorder.deleteAll(p.getUUID());
        say(ctx.getSource(), "Recording is OFF. Deleted " + n + " file(s) of yours from this server. "
                + "If the server owner already copied some, ask them to delete those too.");
        return 1;
    }

    private static void say(CommandSourceStack src, String msg) {
        src.sendSuccess(() -> Component.literal("[TickRecorder] ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal(msg)), false);
    }
}
