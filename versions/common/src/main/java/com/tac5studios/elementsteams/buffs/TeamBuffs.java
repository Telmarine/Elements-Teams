package com.tac5studios.elementsteams.buffs;

import com.tac5studios.elementsteams.util.Players;
import com.electronwill.nightconfig.core.Config;
import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.config.Settings;
import com.tac5studios.elementsteams.progress.Levels;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamStore;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Team buffs: potion effects members get from their team's level (settings.toml [buffs]).
 * Each entry: { level = 2, effect = "minecraft:haste", amplifier = 0 }. With levels off, every team counts as level 1.
 * Effects are short and topped up every 2 seconds, so they end soon after a player leaves the team.
 * nearby_teammates > 0: a buff only applies while that many teammates are within radius blocks.
 */
@EventBusSubscriber(modid = ElementsTeams.MOD_ID, value = Dist.DEDICATED_SERVER)
@SuppressWarnings("unused") // handlers are called by the event bus
public final class TeamBuffs {

    private record Buff(int level, Holder<MobEffect> effect, int amplifier) {}

    private static int timer;

    private TeamBuffs() {}

    public static boolean on() {
        return Features.on(Features.TEAMS, Features.BUFFS);
    }

    /** The buff table, unknown effects skipped. */
    private static List<Buff> table() {
        List<Buff> out = new ArrayList<>();
        for (Config c : Settings.buffs()) {
            ResourceLocation id = c.get("effect") instanceof String s ? ResourceLocation.tryParse(s) : null;
            if (id == null) continue;
            var effect = BuiltInRegistries.MOB_EFFECT.get(id);
            if (effect.isEmpty()) continue;
            int level = c.get("level") instanceof Number n ? Math.max(1, n.intValue()) : 1;
            int amp = c.get("amplifier") instanceof Number n ? Math.max(0, Math.min(9, n.intValue())) : 0;
            out.add(new Buff(level, effect.get(), amp));
        }
        return out;
    }

    /** Effect names the team has now, for /team level and the menu. */
    public static List<String> active(Team t) {
        List<String> out = new ArrayList<>();
        if (!on()) return out;
        int level = Levels.of(t);
        for (Buff b : table()) {
            if (b.level() > level) continue;
            String name = b.effect().value().getDisplayName().getString();
            out.add(b.amplifier() > 0 ? name + " " + (b.amplifier() + 1) : name);
        }
        return out;
    }

    @SubscribeEvent
    @SuppressWarnings("resource") // the level belongs to the server
    public static void onTick(ServerTickEvent.Post e) {
        if (++timer < 40) return;
        timer = 0;
        if (!on()) return;
        List<Buff> table = table();
        if (table.isEmpty()) return;
        int need = Settings.buffNearby();
        double r = Settings.buffRadius();
        for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            Team t = TeamStore.of(p.getUUID());
            if (t == null) continue;
            if (need > 0) {
                int near = 0;
                for (ServerPlayer o : Players.level(p).players()) {
                    if (o != p && t.members.containsKey(o.getUUID()) && o.distanceToSqr(p) <= r * r) near++;
                }
                if (near < need) continue;
            }
            int level = Levels.of(t);
            for (Buff b : table) {
                if (b.level() > level) continue;
                p.addEffect(new MobEffectInstance(b.effect(), 100, b.amplifier(), true, false, true));
            }
        }
    }
}
