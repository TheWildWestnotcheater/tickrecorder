package dev.tickrecorder;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TickRecorderClient implements ClientModInitializer {
    public static final String VERSION = "1.2.0";
    static final Logger LOG = LoggerFactory.getLogger("tickrecorder");

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> Recorder.tick());
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) ->
                dispatcher.register(ClientCommands.literal("tickrec")
                        .executes(ctx -> Commands.help())
                        .then(ClientCommands.literal("help").executes(ctx -> Commands.help()))
                        .then(ClientCommands.literal("start").executes(ctx -> Commands.say(Recorder.start())))
                        .then(ClientCommands.literal("stop").executes(ctx -> Commands.say(Recorder.stop())))
                        .then(ClientCommands.literal("status").executes(ctx -> Commands.say(Recorder.status())))
                        .then(ClientCommands.literal("folder").executes(ctx -> Commands.folder()))
                        .then(ClientCommands.literal("task")
                                .executes(ctx -> Commands.say(Recorder.task("")))
                                .then(ClientCommands.argument("name", StringArgumentType.greedyString())
                                        .executes(ctx -> Commands.say(Recorder.task(StringArgumentType.getString(ctx, "name"))))))));
        LOG.info("[TickRecorder] {} loaded (Minecraft {})", VERSION, Mc.MC);
    }
}
