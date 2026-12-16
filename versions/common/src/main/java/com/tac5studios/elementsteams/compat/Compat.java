package com.tac5studios.elementsteams.compat;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** The calls that differ between the Minecraft versions this jar runs on. One class per version range. */
public interface Compat {

    // ---------- chat and permissions ----------

    ClickEvent runCommand(String command);

    HoverEvent showText(Component text);

    boolean hasOp(ServerPlayer player, int level);

    boolean hasOp(CommandSourceStack source, int level);

    /** A sound only this player hears, at their position. */
    void notifySound(ServerPlayer player, SoundEvent sound, SoundSource source, float volume, float pitch);

    // ---------- entities and particles ----------

    /** The owner of a pet, or null. */
    @Nullable
    UUID ownerId(OwnableEntity e);

    /** Particles only this player sees (shown from far away). */
    void particles(ServerLevel level, ServerPlayer viewer, ParticleOptions particle, double x, double y, double z,
                   int count, double dx, double dy, double dz, double speed);

    // ---------- items ----------

    /** Hides the whole tooltip. */
    void hideTooltip(ItemStack s);

    /** Hides the extra tooltip lines (attributes, enchantments and the like). */
    void hideExtraTooltip(ItemStack s);

    /** A player head's profile. */
    ResolvableProfile headProfile(UUID id, String name);

    // ---------- NBT (reading other team mods' saves) ----------

    /** "" when missing. */
    String str(CompoundTag t, String key);

    boolean bool(CompoundTag t, String key);

    long lng(CompoundTag t, String key);

    /** Empty when missing. */
    CompoundTag compound(CompoundTag t, String key);

    boolean hasCompound(CompoundTag t, String key);

    /** Empty when missing. */
    ListTag list(CompoundTag t, String key);

    Set<String> keys(CompoundTag t);

    /** A UUID saved as an int array, or null. */
    @Nullable
    UUID uuid(CompoundTag t, String key);

    /** A UUID from an int array tag, or null. */
    @Nullable
    UUID uuid(Tag t);

    /** A number tag's value, 0 for anything else. */
    int intOf(Tag t);

    // ---------- players ----------

    /** A player who has joined before, from the server's name cache. */
    Optional<Profile> cached(MinecraftServer server, String name);

    Optional<Profile> cached(MinecraftServer server, UUID id);
}
