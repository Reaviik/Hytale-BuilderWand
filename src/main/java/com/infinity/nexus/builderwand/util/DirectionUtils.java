package com.infinity.nexus.builderwand.util;

import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.protocol.Direction;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.Rotation;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;

public class DirectionUtils {

    public static RotationTuple getRotationFromTransform(Transform transform) {
        if (transform == null) {
            return RotationTuple.NONE;
        }

        Vector3d direction = transform.getDirection();
        double yawRad = Math.atan2(direction.z, direction.x);
        double yawDeg = Math.toDegrees(yawRad);
        yawDeg = 90 - yawDeg;
        yawDeg = (yawDeg + 180) % 360;
        Rotation yawRotation = getYawRotation(yawDeg);

        return RotationTuple.of(yawRotation, Rotation.None);
    }

    private static Rotation getYawRotation(double yawDeg) {
        double normalized = (yawDeg + 45) % 360;

        if (normalized < 90) {
            return Rotation.None;
        } else if (normalized < 180) {
            return Rotation.Ninety;
        } else if (normalized < 270) {
            return Rotation.OneEighty;
        } else {
            return Rotation.TwoSeventy;
        }
    }

    public static String faceFromDirection(Direction dir) {
        if (dir.pitch > 45) return "down";
        if (dir.pitch < -45) return "up";

        float yaw = (dir.yaw % 360 + 360) % 360;

        if (yaw >= 45 && yaw < 135) return "west";
        if (yaw >= 135 && yaw < 225) return "north";
        if (yaw >= 225 && yaw < 315) return "east";
        return "south";
    }
}