/**
 * Copyright (c) 2021 GregTech-6 Team
 *
 * This file is part of GregTech.
 *
 * GregTech is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * GregTech is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with GregTech. If not, see <http://www.gnu.org/licenses/>.
 */
package gregtech.content.cover;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

public final class ComponentCoverFallbackEvents {
    private ComponentCoverFallbackEvents() {}

    private record Initial(ServerPlayer player, ServerLevel level, ChunkPos chunk, long tick) {}

    private static final List<Initial> INITIAL = new ArrayList<>();

    public static void onChunkSent(ServerPlayer player, ChunkPos pos) {
        ComponentCoverFallback.syncChunk(player, pos);
    }

    public static void onChunkWatched(ServerPlayer player, ServerLevel level, ChunkPos pos) {
        INITIAL.add(new Initial(player, level, pos, level.getGameTime() + 1));
    }

    public static void onLevelTickPost(Level level) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        CoverDrops.flushStaleHarvests(serverLevel);
        ComponentCoverFallback.tick(serverLevel);
        if (INITIAL.isEmpty()) return;
        var iterator = INITIAL.iterator();
        while (iterator.hasNext()) {
            var pending = iterator.next();
            if (pending.level() != serverLevel) continue;
            if (pending.player().isRemoved() || pending.player().serverLevel() != serverLevel) {
                iterator.remove();
                continue;
            }
            if (pending.tick() > serverLevel.getGameTime()) continue;
            iterator.remove();
            if (!pending.player().isRemoved()) {
                ComponentCoverFallback.syncChunk(pending.player(), pending.chunk());
            }
        }
    }

    public static void onServerStopped() {
        CoverDrops.clearStaleHarvests();
        INITIAL.clear();
    }
}
