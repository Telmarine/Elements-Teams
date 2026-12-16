package com.tac5studios.elementsteams.compat.v26;

import com.mojang.authlib.GameProfile;
import com.tac5studios.elementsteams.compat.Compat;
import com.tac5studios.elementsteams.compat.Profile;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.component.TooltipDisplay;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Minecraft 26.1 - 26.3. */
@SuppressWarnings("unused") // loaded by name in V
public class Compat26 implements Compat {

    /** The lines that hiding the extra tooltip used to cover. */
    private static final List<DataComponentType<?>> EXTRA = List.of(
            DataComponents.ATTRIBUTE_MODIFIERS, DataComponents.ENCHANTMENTS, DataComponents.STORED_ENCHANTMENTS,
            DataComponents.UNBREAKABLE, DataComponents.DYED_COLOR, DataComponents.TRIM, DataComponents.CAN_BREAK,
            DataComponents.CAN_PLACE_ON, DataComponents.JUKEBOX_PLAYABLE, DataComponents.POTION_CONTENTS,
            DataComponents.BANNER_PATTERNS, DataComponents.CONTAINER, DataComponents.BUNDLE_CONTENTS,
            DataComponents.FIREWORKS, DataComponents.FIREWORK_EXPLOSION);

    @Override
    public ClickEvent runCommand(String command) {
        return new ClickEvent.RunCommand(command);
    }

    @Override
    public HoverEvent showText(Component text) {
        return new HoverEvent.ShowText(text);
    }

    @Override
    public boolean hasOp(ServerPlayer player, int level) {
        return opLevel(player.permissions(), level);
    }

    @Override
    public boolean hasOp(CommandSourceStack source, int level) {
        return opLevel(source.permissions(), level);
    }

    /** Op levels are checked through permission sets from 1.21.11 on. */
    private static boolean opLevel(PermissionSet permissions, int level) {
        return permissions.hasPermission(new Permission.HasCommandLevel(PermissionLevel.byId(level)));
    }

    @Override
    public void notifySound(ServerPlayer player, SoundEvent sound, SoundSource source, float volume, float pitch) {
        player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), source,
                player.getX(), player.getY(), player.getZ(), volume, pitch, player.getRandom().nextLong()));
    }

    @Override
    public @Nullable UUID ownerId(OwnableEntity e) {
        EntityReference<LivingEntity> ref = e.getOwnerReference();
        return ref == null ? null : ref.getUUID();
    }

    @Override
    public void particles(ServerLevel level, ServerPlayer viewer, ParticleOptions particle, double x, double y, double z,
                          int count, double dx, double dy, double dz, double speed) {
        level.sendParticles(viewer, particle, true, true, x, y, z, count, dx, dy, dz, speed);
    }

    @Override
    public void hideTooltip(ItemStack s) {
        s.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(true, TooltipDisplay.DEFAULT.hiddenComponents()));
    }

    @Override
    public void hideExtraTooltip(ItemStack s) {
        TooltipDisplay d = s.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
        for (DataComponentType<?> type : EXTRA) d = d.withHidden(type, true);
        s.set(DataComponents.TOOLTIP_DISPLAY, d);
    }

    @Override
    public ResolvableProfile headProfile(UUID id, String name) {
        return ResolvableProfile.createResolved(new GameProfile(id, name));
    }

    @Override
    public String str(CompoundTag t, String key) {
        return t.getStringOr(key, "");
    }

    @Override
    public boolean bool(CompoundTag t, String key) {
        return t.getBooleanOr(key, false);
    }

    @Override
    public long lng(CompoundTag t, String key) {
        return t.getLongOr(key, 0L);
    }

    @Override
    public CompoundTag compound(CompoundTag t, String key) {
        return t.getCompoundOrEmpty(key);
    }

    @Override
    public boolean hasCompound(CompoundTag t, String key) {
        return t.getCompound(key).isPresent();
    }

    @Override
    public ListTag list(CompoundTag t, String key) {
        return t.getListOrEmpty(key);
    }

    @Override
    public Set<String> keys(CompoundTag t) {
        return t.keySet();
    }

    @Override
    public @Nullable UUID uuid(CompoundTag t, String key) {
        return t.read(key, UUIDUtil.CODEC).orElse(null);
    }

    @Override
    public @Nullable UUID uuid(Tag t) {
        return UUIDUtil.CODEC.parse(NbtOps.INSTANCE, t).result().orElse(null);
    }

    @Override
    public int intOf(Tag t) {
        return t.asInt().orElse(0);
    }

    private static Profile of(NameAndId n) {
        return new Profile(n.id(), n.name());
    }

    @Override
    public Optional<Profile> cached(MinecraftServer server, String name) {
        return server.services().nameToIdCache().get(name).map(Compat26::of);
    }

    @Override
    public Optional<Profile> cached(MinecraftServer server, UUID id) {
        return server.services().nameToIdCache().get(id).map(Compat26::of);
    }
}
