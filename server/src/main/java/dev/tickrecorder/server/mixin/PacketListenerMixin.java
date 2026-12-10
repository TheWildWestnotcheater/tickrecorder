package dev.tickrecorder.server.mixin;

import dev.tickrecorder.server.Recorder;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Three things the server is told by the game but Fabric API has no event for:
 * an arm swing (left click, also into the air), a click on a slot in a menu, and a button in a menu
 * (e.g. turning a page in a lectern). Only noted for players who agreed to be recorded.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class PacketListenerMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleAnimate", at = @At("HEAD"))
    private void tickrecorder$swing(ServerboundSwingPacket packet, CallbackInfo ci) {
        Recorder.onSwing(player);
    }

    @Inject(method = "handleContainerClick", at = @At("HEAD"))
    private void tickrecorder$menuClick(ServerboundContainerClickPacket packet, CallbackInfo ci) {
        Recorder.onMenuClick(player, packet.slotNum(), packet.buttonNum());
    }

    @Inject(method = "handleContainerButtonClick", at = @At("HEAD"))
    private void tickrecorder$menuButton(ServerboundContainerButtonClickPacket packet, CallbackInfo ci) {
        Recorder.onMenuButton(player, packet.buttonId());
    }
}
