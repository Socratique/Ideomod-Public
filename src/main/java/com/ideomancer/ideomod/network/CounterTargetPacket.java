package com.ideomancer.ideomod.network;

import com.ideomancer.ideomod.block.machine.MachineCounterBlock;
import com.ideomancer.ideomod.block.machine.MachineFrameBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client-to-server packet for setting a Machine Counter's N (1-256).
 *
 * Sent when the player clicks -10 / -1 / +1 / +10 in the Machine GUI. Carries
 * the new value; the server checks the block is a Counter and the player is
 * close enough, then clamps the value.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public class CounterTargetPacket {

    private final BlockPos pos;
    private final int target;

    public CounterTargetPacket(BlockPos pos, int target) {
        this.pos = pos;
        this.target = target;
    }

    public static void encode(CounterTargetPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.pos);
        buf.writeInt(msg.target);
    }

    public static CounterTargetPacket decode(FriendlyByteBuf buf) {
        return new CounterTargetPacket(buf.readBlockPos(), buf.readInt());
    }

    public static void handle(CounterTargetPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;
            if (!ModNetworking.hasMenuOpen(player, msg.pos)) return;
            if (player.distanceToSqr(msg.pos.getX() + 0.5, msg.pos.getY() + 0.5, msg.pos.getZ() + 0.5) > 64.0) return;
            if (!(player.level().getBlockState(msg.pos).getBlock() instanceof MachineCounterBlock)) return;
            if (!(player.level().getBlockEntity(msg.pos) instanceof MachineFrameBlockEntity machineBE)) return;
            machineBE.setCounterTarget(msg.target);
            machineBE.syncToClients();
        });
        ctx.setPacketHandled(true);
    }
}
