package com.tac5studios.elementsteams.compat.v3;

import com.mojang.authlib.GameProfile;
import com.tac5studios.elementsteams.compat.Compat;
import com.tac5studios.elementsteams.compat.Profile;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Minecraft 1.21.3 - 1.21.4. */
@SuppressWarnings("unused") // loaded by name in V
public class Compat3 implements Compat {

    /** sendParticles to one player: (…, boolean, …) on 1.21.3, (…, boolean, boolean, …) from 1.21.4. */
    private static final Method PARTICLES = particleMethod();

    private static Method particleMethod() {
        Method found = null;
        for (Method m : ServerLevel.class.getMethods()) {
            if (!m.getName().equals("sendParticles")) continue;
            Class<?>[] p = m.getParameterTypes();
            if ((p.length == 11 || p.length == 12) && p[0] == ServerPlayer.class && p[1] == ParticleOptions.class && p[2] == boolean.class
                    && (found == null || p.length > found.getParameterCount())) found = m;
        }
        if (found == null) throw new IllegalStateException("[Teams] ServerLevel.sendParticles(ServerPlayer, …) not found");
        return found;
    }

    @Override
    public ClickEvent runCommand(String command) {
        return new ClickEvent(ClickEvent.Action.RUN_COMMAND, command);
    }

    @Override
    public HoverEvent showText(Component text) {
        return new HoverEvent(HoverEvent.Action.SHOW_TEXT, text);
    }

    @Override
    public boolean hasOp(ServerPlayer player, int level) {
        return player.hasPermissions(level);
    }

    @Override
    public boolean hasOp(CommandSourceStack source, int level) {
        return source.hasPermission(level);
    }

    @Override
    public void notifySound(ServerPlayer player, SoundEvent sound, SoundSource source, float volume, float pitch) {
        player.playNotifySound(sound, source, volume, pitch);
    }

    @Override
    public @Nullable UUID ownerId(OwnableEntity e) {
        return e.getOwnerUUID();
    }

    @Override
    public void particles(ServerLevel level, ServerPlayer viewer, ParticleOptions particle, double x, double y, double z,
                          int count, double dx, double dy, double dz, double speed) {
        try {
            if (PARTICLES.getParameterCount() == 11) PARTICLES.invoke(level, viewer, particle, true, x, y, z, count, dx, dy, dz, speed);
            else PARTICLES.invoke(level, viewer, particle, true, true, x, y, z, count, dx, dy, dz, speed);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("[Teams] Could not send particles", e);
        }
    }

    @Override
    public void hideTooltip(ItemStack s) {
        s.set(DataComponents.HIDE_TOOLTIP, Unit.INSTANCE);
    }

    @Override
    public void hideExtraTooltip(ItemStack s) {
        s.set(DataComponents.HIDE_ADDITIONAL_TOOLTIP, Unit.INSTANCE);
    }

    @Override
    public ResolvableProfile headProfile(UUID id, String name) {
        return new ResolvableProfile(new GameProfile(id, name));
    }

    @Override
    public String str(CompoundTag t, String key) {
        return t.getString(key);
    }

    @Override
    public boolean bool(CompoundTag t, String key) {
        return t.getBoolean(key);
    }

    @Override
    public long lng(CompoundTag t, String key) {
        return t.getLong(key);
    }

    @Override
    public CompoundTag compound(CompoundTag t, String key) {
        return t.getCompound(key);
    }

    @Override
    public boolean hasCompound(CompoundTag t, String key) {
        return t.contains(key, Tag.TAG_COMPOUND);
    }

    @Override
    public ListTag list(CompoundTag t, String key) {
        return t.get(key) instanceof ListTag l ? l : new ListTag();
    }

    @Override
    public Set<String> keys(CompoundTag t) {
        return t.getAllKeys();
    }

    @Override
    public @Nullable UUID uuid(CompoundTag t, String key) {
        return t.hasUUID(key) ? t.getUUID(key) : null;
    }

    @Override
    public @Nullable UUID uuid(Tag t) {
        try {
            return NbtUtils.loadUUID(t);
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Override
    public int intOf(Tag t) {
        return t instanceof NumericTag n ? n.getAsInt() : 0;
    }

    @Override
    public Optional<Profile> cached(MinecraftServer server, String name) {
        var cache = server.getProfileCache();
        return cache == null ? Optional.empty() : cache.get(name).map(Compat3::of);
    }

    @Override
    public Optional<Profile> cached(MinecraftServer server, UUID id) {
        var cache = server.getProfileCache();
        return cache == null ? Optional.empty() : cache.get(id).map(Compat3::of);
    }

    private static Profile of(GameProfile g) {
        return new Profile(g.getId(), g.getName());
    }
}
