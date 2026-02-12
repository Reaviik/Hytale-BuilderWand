package com.infinity.nexus.builderwand.util;

import com.buuz135.simpleclaims.claim.ClaimManager;
import com.buuz135.simpleclaims.claim.party.PartyInfo;
import com.buuz135.simpleclaims.claim.party.PartyOverrides;
import com.hypixel.hytale.math.vector.Vector3i;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.orbisguard.protection.managers.RegionManager;

import java.util.function.Predicate;

public class CanPlaceOrClaim {
    private static Boolean simpleClaimsAvailable = null;

    public static boolean isSimpleClaimsAvailable() {
        if (simpleClaimsAvailable == null) {
            try {
                Class.forName("com.buuz135.simpleclaims.claim.ClaimManager");
                simpleClaimsAvailable = true;
                Logger.info("SimpleClaims detected and integrated");
            } catch (ClassNotFoundException e) {
                simpleClaimsAvailable = false;
                Logger.info("SimpleClaims not found, proceeding without claims protection");
            }
        }
        return simpleClaimsAvailable;
    }

    public static boolean canPlayerBuildAt(PlayerRef playerRef, World world, Vector3i position) {
        if (!isSimpleClaimsAvailable()) {
            return true;
        }

        try {
            if (playerRef == null) return true;

            ClaimManager claimManager = ClaimManager.getInstance();
            RegionManager orbsManager = null;
            if (claimManager == null) {
                return true;
            }

            Predicate<PartyInfo> defaultInteract = PartyInfo::isBlockInteractEnabled;

            boolean isClaim = claimManager.isAllowedToInteract(
                    playerRef.getUuid(),
                    world.getName(),
                    position.getX(),
                    position.getZ(),
                    defaultInteract,
                    PartyOverrides.PARTY_PROTECTION_INTERACT
            );


            return isClaim;
        } catch (Exception e) {
            Logger.warn("Error checking SimpleClaims permissions: " + e.getMessage());
            return true; // Fail-safe: permite construção em caso de erro
        }
    }
}
