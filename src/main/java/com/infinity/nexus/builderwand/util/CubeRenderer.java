package com.infinity.nexus.builderwand.util;

import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.protocol.DebugShape;
import com.hypixel.hytale.protocol.Vector3f;
import com.hypixel.hytale.protocol.packets.player.DisplayDebug;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.infinity.nexus.builderwand.BuilderWand;

public class CubeRenderer {
        static boolean isUseCustomRender = BuilderWand.getInstance().getConfig().isUseCustomRender();

    public static void renderCube(PlayerRef playerRef, Vector3d position, Vector3f color) {
        if(!isUseCustomRender){
            return;
        }
        float centerX = (float) position.x;
        float centerY = (float) position.y;
        float centerZ = (float) position.z;

        float scaleX = 1.01f;
        float scaleY = 1.01f;
        float scaleZ = 1.01f;

        sendCubeAtInternal(playerRef, centerX, centerY, centerZ, scaleX, scaleY, scaleZ, color);
    }

    private static void sendCubeAtInternal(PlayerRef playerRef,
                                           float x, float y, float z,
                                           float scaleX, float scaleY, float scaleZ,
                                           Vector3f color) {
        float[] matrix = new float[16];

        matrix[0] = scaleX;
        matrix[5] = scaleY;
        matrix[10] = scaleZ;
        matrix[15] = 1.0F;

        matrix[12] = x;
        matrix[13] = y;
        matrix[14] = z;

        matrix[1] = 0.0F; matrix[2] = 0.0F; matrix[3] = 0.0F;
        matrix[4] = 0.0F; matrix[6] = 0.0F; matrix[7] = 0.0F;
        matrix[8] = 0.0F; matrix[9] = 0.0F; matrix[11] = 0.0F;

        DisplayDebug packet = new DisplayDebug(
                DebugShape.Cube,
                matrix,
                color,
                0.1F,
                true,
                null
        );

        playerRef.getPacketHandler().write(packet);
    }
}