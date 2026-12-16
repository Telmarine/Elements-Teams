package com.tac5studios.elementsteams.compat.v5;

import com.tac5studios.elementsteams.compat.v3.Compat3;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TooltipDisplay;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Minecraft 1.21.5 - 1.21.8. */
@SuppressWarnings("unused") // loaded by name in V
public class Compat5 extends Compat3 {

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
    public @Nullable UUID ownerId(OwnableEntity e) {
        EntityReference<LivingEntity> ref = e.getOwnerReference();
        return ref == null ? null : ref.getUUID();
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
}
