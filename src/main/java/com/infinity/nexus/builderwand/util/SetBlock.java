package com.infinity.nexus.builderwand.util;

import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.math.vector.Vector3i;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.accessor.BlockAccessor;

import java.awt.*;

public class SetBlock {
    public static boolean setBlockAt(World world, Vector3i pos, String blockToPlace, PlayerRef playerRef) {
        // Verificar SE PODE construir
        if(!verifyClaim(playerRef, world, pos)) {
            // NÃO pode construir
            return false;
        }

        // PODE construir - colocar bloco
        RotationTuple rotation = DirectionUtils.getRotationFromTransform(playerRef.getTransform());
        long chunkIndex = ChunkUtil.indexChunkFromBlock(pos.x, pos.z);
        BlockAccessor chunk = world.getChunk(chunkIndex);

        Logger.debug("Placing block %s at [%d, %d, %d] (Chunk index: %d)",
                blockToPlace, pos.x, pos.y, pos.z, chunkIndex);
        chunk.placeBlock(pos.x, pos.y, pos.z, blockToPlace, rotation, 1, true);
        return true;
    }

    private static boolean verifyClaim(PlayerRef playerRef, World world, Vector3i pos){
        // Se NÃO pode construir, retorna false e mostra mensagem
        if (!CanPlaceOrClaim.canPlayerBuildAt(playerRef, world, pos)) {
            Logger.debug("Skipping pos [%d, %d, %d]: player lacks SimpleClaims permission",
                    pos.x, pos.y, pos.z);
            playerRef.sendMessage(Message
                    .translation("server.message.Infinity_Nexus_BuildersWands.no_permission")
                    .color(Color.RED));
            return false;
        }
        return true; // Pode construir
    }
}
