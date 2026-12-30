package com.stormarena;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class StormArena implements ModInitializer {
    static final Map<UUID, Fighter> FIGHTERS = new HashMap<>();

    static Fighter of(ServerPlayerEntity p) {
        return FIGHTERS.computeIfAbsent(p.getUuid(), id -> new Fighter());
    }

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playC2S().register(Net.Action.ID, Net.Action.CODEC);
        PayloadTypeRegistry.playS2C().register(Net.State.ID, Net.State.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(Net.Action.ID,
                (payload, context) -> Combat.handle(context.player(), payload.id()));

        ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> FIGHTERS.remove(handler.player.getUuid()));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                Fighter f = of(p);
                if (!p.isAlive()) { f.blocking = false; f.flurry = 0; continue; }
                f.tick();
                Combat.tickFlurry(p, f);
                if (server.getTicks() % 2 == 0 && ServerPlayNetworking.canSend(p, Net.State.ID)) {
                    ServerPlayNetworking.send(p, new Net.State(f.meter, f.awaken, f.cooldown[0], f.cooldown[1],
                            f.cooldown[2], f.cooldown[3], f.dashCooldown, f.combo));
                }
            }
        });
    }
}
