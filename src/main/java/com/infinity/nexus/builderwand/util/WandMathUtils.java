package com.infinity.nexus.builderwand.util;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.iterator.BlockIterator;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3i;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockChunk;
import com.hypixel.hytale.server.core.universe.world.chunk.WorldChunk;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import com.hypixel.hytale.server.core.util.TargetUtil;
import com.infinity.nexus.builderwand.BuilderWand;
import com.infinity.nexus.builderwand.config.BuilderWandConfig;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.hypixel.hytale.builtin.buildertools.tooloperations.ToolOperation.MAX_DISTANCE;

public class WandMathUtils {
    public static int getBlockId(World world, int x, int y, int z) {
        if (y < 0 || y >= 320) {
            return 0;
        }
        long chunkIndex = ChunkUtil.indexChunkFromBlock((int) x, (int) z);
        WorldChunk chunk = world.getChunkIfLoaded(chunkIndex);
        if (chunk == null) {
            Logger.debug("Chunk %d at [%d, %d] is not loaded! Cannot get block at [%d, %d, %d]", chunkIndex, x >> 5,
                    z >> 5, x, y, z);
            return 0;
        }
        return chunk.getBlock(x & 0x1F, y, z & 0x1F);
    }

    public static BlockType getBlockType(World world, int x, int y, int z) {
        int id = WandMathUtils.getBlockId(world, x, y, z);
        return id == 0 ? null : (BlockType) BlockType.getAssetMap().getAsset(id);
    }

    public static WandTarget getWandTarget(Player player, Store<EntityStore> store, Ref<EntityStore> ref) {
        Transform look = TargetUtil.getLook(ref, store);

        // Usar TargetUtil para pegar o bloco olhado com precisão
        Vector3i hitBlock = TargetUtil.getTargetBlock(ref, 10, store);

        if (hitBlock == null) {
            return null;
        }

        Vector3d eyePos = look.getPosition();
        Vector3d dir = look.getDirection();

        // Calcular o ponto de impacto mais preciso
        Vector3d hitPoint = getPreciseHitPoint(player.getWorld(), eyePos, dir, 5.0);

        // Determinar qual face foi atingida baseada no ponto de impacto
        Vector3i face = determineFaceFromHitPoint(hitBlock, hitPoint);

        return new WandTarget(hitBlock, face);
    }

    private static Vector3d getPreciseHitPoint(World world, Vector3d start, Vector3d dir, double maxDist) {
        // Iteração mais precisa para encontrar ponto exato de colisão
        Vector3d current = new Vector3d(start);
        double step = 0.1;

        for (double t = 0; t < maxDist; t += step) {
            current.x = start.x + dir.x * t;
            current.y = start.y + dir.y * t;
            current.z = start.z + dir.z * t;

            Vector3i blockPos = new Vector3i(
                    (int) Math.floor(current.x),
                    (int) Math.floor(current.y),
                    (int) Math.floor(current.z));

            int blockId = WandMathUtils.getBlockId(world, blockPos.x, blockPos.y, blockPos.z);
            if (blockId != 0) {
                return current;
            }
        }

        return new Vector3d(
                start.x + dir.x * maxDist,
                start.y + dir.y * maxDist,
                start.z + dir.z * maxDist);
    }

    private static Vector3i determineFaceFromHitPoint(Vector3i blockPos, Vector3d hitPoint) {
        // Converter hitPoint para coordenadas relativas ao bloco (0 a 1)
        double relX = hitPoint.x - blockPos.x;
        double relY = hitPoint.y - blockPos.y;
        double relZ = hitPoint.z - blockPos.z;

        // Determinar qual face está mais próxima do ponto de impacto
        double minDist = Double.MAX_VALUE;
        Vector3i face = new Vector3i(0, 0, 0);

        // Testar as 6 faces
        if (relX < 0.1) {
            face.x = -1;
        } else if (relX > 0.9) {
            face.x = 1;
        } else if (relY < 0.1) {
            face.y = -1;
        } else if (relY > 0.9) {
            face.y = 1;
        } else if (relZ < 0.1) {
            face.z = -1;
        } else if (relZ > 0.9) {
            face.z = 1;
        }

        // Se não detectou uma face clara, usar a mais próxima
        if (face.x == 0 && face.y == 0 && face.z == 0) {
            double distToLeft = relX;
            double distToRight = 1 - relX;
            double distToBottom = relY;
            double distToTop = 1 - relY;
            double distToFront = relZ;
            double distToBack = 1 - relZ;

            double[] distances = {
                    distToLeft, distToRight, distToBottom, distToTop, distToFront, distToBack
            };

            int minIndex = 0;
            for (int i = 1; i < distances.length; i++) {
                if (distances[i] < distances[minIndex]) {
                    minIndex = i;
                }
            }

            // Mapear índice para face
            switch (minIndex) {
                case 0:
                    face.x = -1;
                    break;
                case 1:
                    face.x = 1;
                    break;
                case 2:
                    face.y = -1;
                    break;
                case 3:
                    face.y = 1;
                    break;
                case 4:
                    face.z = -1;
                    break;
                case 5:
                    face.z = 1;
                    break;
            }
        }

        return face;
    }

    public static List<Vector3i> getConnectedBlocks(World world, Vector3i startPos, Vector3i face, int limit,
                                                    BuilderWandConfig.WandTier tier) {
        ArrayList<Vector3i> result = new ArrayList<>();
        int targetId = WandMathUtils.getBlockId(world, startPos.x, startPos.y, startPos.z);

        if (targetId == 0) {
            Logger.debug("getConnectedBlocks abort: clicked block at %s is air or chunk not loaded (targetId=0)", startPos);
            return result;
        }

        // NOVO LOG: Adicionar informação sobre o tipo de bloco
        BlockType sourceType = getBlockType(world, startPos.x, startPos.y, startPos.z);
        if (sourceType != null) {
            Logger.debug("Source block type: %s (id: %d)", sourceType.getId(), targetId);
        }

        // NOVO LOG: Verificar se o tier pode colocar este bloco
        if (tier != null && sourceType != null) {
            boolean canPlace = tier.canPlaceBlock(sourceType.getId());
            Logger.debug("Tier %s can place block %s: %s", tier.getTier(), sourceType.getId(), canPlace);
        }

        LinkedList<Vector3i> queue = new LinkedList<>();
        HashSet<Vector3i> visited = new HashSet<>();
        queue.add(startPos);
        visited.add(startPos);

        // Todas as direções possíveis (incluindo diagonais)
        List<Vector3i> directions = new ArrayList<>();

        // Adiciona todas as direções exceto a oposta à face de colocação
        if (face.x != 0) {
            // Se colocando na face X, expande em Y e Z (plano YZ)
            // Direções ortogonais
            directions.add(new Vector3i(0, 1, 0));
            directions.add(new Vector3i(0, -1, 0));
            directions.add(new Vector3i(0, 0, 1));
            directions.add(new Vector3i(0, 0, -1));

            // Diagonais no plano YZ
            directions.add(new Vector3i(0, 1, 1));
            directions.add(new Vector3i(0, 1, -1));
            directions.add(new Vector3i(0, -1, 1));
            directions.add(new Vector3i(0, -1, -1));

            // Também na mesma direção X se quiser expandir na linha
            directions.add(new Vector3i(face.x, 0, 0));

        } else if (face.y != 0) {
            // Se colocando na face Y, expande em X e Z (plano XZ)
            // Direções ortogonais
            directions.add(new Vector3i(1, 0, 0));
            directions.add(new Vector3i(-1, 0, 0));
            directions.add(new Vector3i(0, 0, 1));
            directions.add(new Vector3i(0, 0, -1));

            // Diagonais no plano XZ
            directions.add(new Vector3i(1, 0, 1));
            directions.add(new Vector3i(1, 0, -1));
            directions.add(new Vector3i(-1, 0, 1));
            directions.add(new Vector3i(-1, 0, -1));

            // Também na mesma direção Y
            directions.add(new Vector3i(0, face.y, 0));

        } else if (face.z != 0) {
            // Se colocando na face Z, expande em X e Y (plano XY)
            // Direções ortogonais
            directions.add(new Vector3i(1, 0, 0));
            directions.add(new Vector3i(-1, 0, 0));
            directions.add(new Vector3i(0, 1, 0));
            directions.add(new Vector3i(0, -1, 0));

            // Diagonais no plano XY
            directions.add(new Vector3i(1, 1, 0));
            directions.add(new Vector3i(1, -1, 0));
            directions.add(new Vector3i(-1, 1, 0));
            directions.add(new Vector3i(-1, -1, 0));

            // Também na mesma direção Z
            directions.add(new Vector3i(0, 0, face.z));
        }

        while (!queue.isEmpty() && result.size() < limit) {
            Vector3i current = queue.poll();
            result.add(current);
            Logger.debug("Starting connected blocks search from [%d, %d, %d] facing [%d, %d, %d]",
                    startPos.x, startPos.y, startPos.z, face.x, face.y, face.z);
            Logger.debug("Using %d directions for expansion", directions.size());

            for (Vector3i dir : directions) {
                Vector3i neighbor = new Vector3i(
                        current.x + dir.x,
                        current.y + dir.y,
                        current.z + dir.z);

                if (visited.contains(neighbor))
                    continue;

                int neighborId = WandMathUtils.getBlockId(world, neighbor.x, neighbor.y, neighbor.z);
                if (neighborId != targetId) {
                    Logger.debug("Neighbor [%d, %d, %d] is different block (id: %d vs target: %d)",
                            neighbor.x, neighbor.y, neighbor.z, neighborId, targetId);
                    continue;
                }

                // Verificar se é o mesmo tipo de bloco
                if (WandMathUtils.getBlockId(world, neighbor.x, neighbor.y, neighbor.z) != targetId)
                    continue;

                // Verificar se a posição de colocação está livre
                Vector3i checkPos = new Vector3i(
                        neighbor.x + face.x,
                        neighbor.y + face.y,
                        neighbor.z + face.z);

                if (!WandMathUtils.isReplaceable(world, checkPos.x, checkPos.y, checkPos.z, tier))
                    continue;

                visited.add(neighbor);
                queue.add(neighbor);
            }
        }

        Logger.debug("[Debug] Connected blocks = " + result.size());

        return result;
    }

    private static boolean isReplaceable(World world, int x, int y, int z, BuilderWandConfig.WandTier tier) {
        int id = WandMathUtils.getBlockId(world, x, y, z);

        // NOVO LOG
        Logger.debug("Checking if position [%d, %d, %d] (block id: %d) is replaceable", x, y, z, id);

        if (id == 0) {
            Logger.debug("Position [%d, %d, %d] is AIR - replaceable", x, y, z);
            return true; // Ar sempre é substituível
        }

        BlockType t = BlockType.getAssetMap().getAsset(id);
        if (t == null) {
            Logger.debug("Position [%d, %d, %d] - BlockType is null", x, y, z);
            return false;
        }

        String blockId = t.getId();
        Logger.debug("Position [%d, %d, %d] - Block ID: %s", x, y, z, blockId);

        // 1. Primeiro verificar se é um bloco substituível pelo tier
        if (tier != null && tier.canReplaceBlock(blockId)) {
            Logger.debug("Tier allows replacing block %s", blockId);
            return true;
        }

        // 2. Fallback for default blocks that are always replaceable
        boolean isFluid = blockId.equals("Water") || blockId.equals("Lava");
        Logger.debug("Is fluid block: %s", isFluid);

        return isFluid;
    }

    public static boolean isBlockOccupiedByPlayer(Vector3d playerPos, int x, int y, int z) {
        double pW = 0.3;
        return playerPos.x - pW < (double) (x + 1) && playerPos.x + pW > (double) x && playerPos.y < (double) (y + 1)
                && playerPos.y + 1.8 > (double) y && playerPos.z - pW < (double) (z + 1)
                && playerPos.z + pW > (double) z;
    }

    public static List<Vector3d> generateParticlePoints(List<Vector3i> placementPositions, int maxBudget) {
        ArrayList<Vector3d> finalPoints = new ArrayList<Vector3d>();
        int limit = Math.min(placementPositions.size(), maxBudget);

        for (int i = 0; i < limit; i++) {
            Vector3i pos = placementPositions.get(i);
            Vector3d center = new Vector3d(pos.x + 0.5, pos.y + 0.5, pos.z + 0.5);
            finalPoints.add(center);
        }

        return finalPoints;
    }

    public static boolean isPlayerCrouching(Player player) {
        if (player == null)
            return false;

        Ref<EntityStore> ref = player.getReference();
        if (ref == null || !ref.isValid())
            return false;

        Store<EntityStore> store = ref.getStore();
        MovementStatesComponent movementComponent = store.getComponent(ref, MovementStatesComponent.getComponentType());

        if (movementComponent == null)
            return false;
        return movementComponent.getMovementStates().crouching;
    }

    public record WandTarget(Vector3i blockPos, Vector3i face) {
    }
}
