// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.server;

import java.util.UUID;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class FlightNoClip {
    private record Session(MinecraftServer server, UUID playerId) {}

    // 单人客户端与内置服务端在同一进程，开关通过不可变快照共享。
    private static volatile Session session;
    private static MinecraftServer clientServer;

    // 安全位置仅在内置服务端线程更新。
    private static ServerPlayer passingPlayer;
    private static ServerLevel safeLevel;
    private static Vec3 safePosition;

    private FlightNoClip() {}

    public static void setClientServer(MinecraftServer server) {
        if (clientServer != server) session = null;
        clientServer = server;
    }

    public static boolean isLocalOwner(ServerPlayer player) {
        return player.server.isSingleplayerOwner(player.getGameProfile());
    }

    public static boolean enabled(ServerPlayer player) {
        return matches(session, player.server, player);
    }

    public static void setEnabled(ServerPlayer player, boolean enabled) {
        if (!isLocalOwner(player)) return;
        if (enabled) {
            session = new Session(player.server, player.getUUID());
            update(player);
        } else if (enabled(player)) {
            finishFlight(player);
            session = null;
        }
    }

    public static boolean activeOnClient(Player player) {
        return clientServer != null && matches(session, clientServer, player) && canPassThrough(player);
    }

    private static boolean matches(Session state, MinecraftServer server, Player player) {
        return state != null && state.server() == server && state.playerId().equals(player.getUUID());
    }

    private static boolean canPassThrough(Player player) {
        return player.getAbilities().mayfly && player.getAbilities().flying && player.isAlive()
            && !player.isPassenger() && !player.isSleeping() && !player.isSpectator();
    }

    public static void update(ServerPlayer player) {
        if (!enabled(player)) return;
        if (!canPassThrough(player)) {
            finishFlight(player);
            return;
        }
        ServerLevel level = player.serverLevel();
        if (passingPlayer != player || safeLevel != level) safePosition = null;
        passingPlayer = player;
        safeLevel = level;
        if (isClear(player, player.getBoundingBox())) safePosition = player.position();
        player.noPhysics = true;
    }

    private static void finishFlight(ServerPlayer player) {
        if (passingPlayer != player) return;
        player.noPhysics = player.isSpectator();
        if (safeLevel == player.serverLevel() && safePosition != null && player.isAlive() && !player.isSpectator()
                && !isClear(player, player.getBoundingBox())) {
            AABB destination = player.getBoundingBox().move(safePosition.subtract(player.position()));
            if (isClear(player, destination)) {
                player.connection.teleport(safePosition.x, safePosition.y, safePosition.z, player.getYRot(), player.getXRot());
            }
        }
        clearPosition();
    }

    private static boolean isClear(ServerPlayer player, AABB box) {
        return !player.serverLevel().getBlockCollisions(player, box).iterator().hasNext();
    }

    public static void forget(ServerPlayer player) {
        if (enabled(player)) session = null;
        if (passingPlayer == player) {
            clearPosition();
        }
    }

    private static void clearPosition() {
        passingPlayer = null;
        safeLevel = null;
        safePosition = null;
    }
}
