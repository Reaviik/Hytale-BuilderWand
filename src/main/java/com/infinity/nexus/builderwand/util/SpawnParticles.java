package com.infinity.nexus.builderwand.util;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.protocol.Vector3f;
import com.hypixel.hytale.protocol.Vector3i;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.ParticleUtil;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.awt.*;
import java.util.List;

public class SpawnParticles {
    public static void spawnBuilderParticles(List<Vector3d> points, Store<EntityStore> store,
            Ref<EntityStore> playerRef, Player player) {
        TransformComponent trans = store.getComponent(playerRef, TransformComponent.getComponentType());
        if (trans == null) {
            return;
        }
        Vector3d playerPos = trans.getPosition();
        for (Vector3d pos : points) {
            Vector3d delta = playerPos.clone().subtract(pos);
            double distSq = delta.squaredLength();
            if (!(distSq > 0.0))
                continue;
            double dist = Math.sqrt(distSq);
            Vector3d adjustedPos = pos.clone().addScaled(delta, 0.05 / dist);

            if (WandMathUtils.isPlayerCrouching(player)) {
                ParticleUtil.spawnParticleEffect("Infinity_Nexus_BuildersWands_Spawn_Undo", adjustedPos, store);
                CubeRenderer.renderCube(player.getPlayerRef(), adjustedPos, new Vector3f(1.0F, 1.0F, 0.0F));
                return;
            }

            ParticleUtil.spawnParticleEffect("Infinity_Nexus_BuildersWands_Spawn_Blue", adjustedPos, store);
            CubeRenderer.renderCube(player.getPlayerRef(), adjustedPos, new Vector3f(0.0F, 0.0F, 1.0F));
        }
    }

    public static void spawnSymmetryParticles(List<Vector3d> points, Store<EntityStore> store,
            Ref<EntityStore> playerRef, Player player) {
        TransformComponent trans = store.getComponent(playerRef, TransformComponent.getComponentType());
        if (trans == null) {
            return;
        }
        Vector3d playerPos = trans.getPosition();
        for (Vector3d pos : points) {
            Vector3d delta = playerPos.clone().subtract(pos);
            double distSq = delta.squaredLength();
            if (!(distSq > 0.0))
                continue;
            double dist = Math.sqrt(distSq);
            Vector3d adjustedPos = pos.clone().addScaled(delta, 0.05 / dist);

            if (WandMathUtils.isPlayerCrouching(player)) {
                ParticleUtil.spawnParticleEffect("Infinity_Nexus_BuildersWands_Spawn_Undo", adjustedPos, store);
                CubeRenderer.renderCube(player.getPlayerRef(), adjustedPos, new Vector3f(1.0F, 1.0F, 0.0F));
                return;
            }

            ParticleUtil.spawnParticleEffect("Infinity_Nexus_BuildersWands_Spawn_Symmetry", adjustedPos, store);
            CubeRenderer.renderCube(player.getPlayerRef(), adjustedPos, new Vector3f(0.0F, 1.0F, 1.0F));
        }
    }

    public static void spawnReplacerParticles(List<Vector3d> points, Store<EntityStore> store,
            Ref<EntityStore> playerRef, Player player) {
        TransformComponent trans = store.getComponent(playerRef, TransformComponent.getComponentType());
        if (trans == null) {
            return;
        }
        Vector3d playerPos = trans.getPosition();
        for (Vector3d pos : points) {
            Vector3d delta = playerPos.clone().subtract(pos);
            double distSq = delta.squaredLength();
            if (!(distSq > 0.0))
                continue;
            double dist = Math.sqrt(distSq);
            Vector3d adjustedPos = pos.clone().addScaled(delta, 0.05 / dist);
            CubeRenderer.renderCube(player.getPlayerRef(), adjustedPos, new Vector3f(0.0F, 1.0F, 0.0F));
            adjustedPos.setY(adjustedPos.y + 1);
            ParticleUtil.spawnParticleEffect("Infinity_Nexus_BuildersWands_Spawn_Replace", adjustedPos, store);
        }
    }
}
