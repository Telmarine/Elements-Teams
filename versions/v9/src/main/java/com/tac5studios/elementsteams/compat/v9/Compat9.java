package com.tac5studios.elementsteams.compat.v9;

import com.mojang.authlib.GameProfile;
import com.tac5studios.elementsteams.compat.Profile;
import com.tac5studios.elementsteams.compat.v5.Compat5;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.Optional;
import java.util.UUID;

/** Minecraft 1.21.9 - 1.21.10: NameAndId player names. */
@SuppressWarnings("unused") // loaded by name in V
public class Compat9 extends Compat5 {

    private static Profile of(NameAndId n) {
        return new Profile(n.id(), n.name());
    }

    @Override
    public ResolvableProfile headProfile(UUID id, String name) {
        return ResolvableProfile.createResolved(new GameProfile(id, name));
    }

    @Override
    public Optional<Profile> cached(MinecraftServer server, String name) {
        return server.services().nameToIdCache().get(name).map(Compat9::of);
    }

    @Override
    public Optional<Profile> cached(MinecraftServer server, UUID id) {
        return server.services().nameToIdCache().get(id).map(Compat9::of);
    }
}
