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
package gregtech.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gregtech.content.cover.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Cover rendering for native GT hosts tracked by the fallback lifecycle. */
public final class ComponentCoverFallbackRenderer {

    private ComponentCoverFallbackRenderer() {}

    public static void receive(gregtech.network.PacketSyncComponentCovers packet) {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.hasChunkAt(packet.pos())) return;
        var owner = level.getBlockEntity(packet.pos());
        var packetType = packet.entityTypeId();
        if (owner != null
                && packetType.equals(
                        net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(owner.getType())))
            ComponentCoverFallback.read(owner, packet.tag(), level.registryAccess());
    }

    public static void render(PoseStack pose, Vec3 camera, Frustum frustum) {
        var minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        if (level == null) return;
        var buffers = minecraft.renderBuffers().bufferSource();
        for (var owner : ComponentCoverFallback.active()) {
            if (owner.getLevel() != level
                    || owner.isRemoved()
                    || !frustum.isVisible(new net.minecraft.world.phys.AABB(owner.getBlockPos()))) continue;
            var pos = owner.getBlockPos();
            pose.pushPose();
            pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
            int light = LevelRenderer.getLightColor(level, pos);
            var host = (PanelCoverHost) owner;
            for (var side : Direction.values()) PanelCoverRenderer.renderFace(host, side, pose, buffers, light);
            if (owner instanceof gregtech.content.logistics.LogisticsCoverHost logistics)
                LogisticsCoverRenderer.renderFaces(owner, logistics, pose, buffers, light);
            pose.popPose();
        }
    }
}
