package com.tac5studios.elementsteams.team;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** A saved place: the team home or a team warp. */
public final class Spot {

    public String dim;
    public double x, y, z;
    public float yaw, pitch;

    public Spot() {}

    public Spot(String dim, double x, double y, double z, float yaw, float pitch) {
        this.dim = dim;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
    }

    @SuppressWarnings("resource") // the level belongs to the server
    public static Spot of(ServerPlayer p) {
        return new Spot(p.level().dimension().location().toString(), p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot());
    }

    /** The world this spot is in, or null when that dimension isn't loaded on this server. */
    public ServerLevel level(MinecraftServer server) {
        ResourceLocation id = ResourceLocation.tryParse(dim == null ? "" : dim);
        return id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
    }

    public String coords() {
        return (int) Math.floor(x) + ", " + (int) Math.floor(y) + ", " + (int) Math.floor(z);
    }
}
