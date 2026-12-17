package dev.unn.aio;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;

import java.util.*;

/** Incremental scanner with a deliberately sparse lava overlay. */
public final class Scanner {
    private record Hit(BlockPos pos, Ore ore) {
        boolean isLava() { return ore == null; }
    }
    private record ChunkRef(int x, int z) {}
    private record LavaCell(int x, int y, int z) {}

    private static final int LAVA_CELL_SIZE = 8;
    private static final int MAX_LAVA_PER_CHUNK = 6;
    private static final double LAVA_MARKER_SEPARATION_SQR = 64.0;

    private static final Map<ChunkRef, List<Hit>> FOUND = new HashMap<>();
    private static final ArrayDeque<ChunkRef> QUEUE = new ArrayDeque<>();
    private static List<Hit> visibleOres = List.of();
    private static List<Hit> visibleLava = List.of();
    private static Object level;
    private static int ticks;
    private static int cooldown;
    private static int lastChunkX = Integer.MIN_VALUE;
    private static int lastChunkZ = Integer.MIN_VALUE;
    /** Distance to the nearest lava inside the warning range, or -1. */
    public static double nearestLava = -1;

    private Scanner() {}

    public static void reset() {
        FOUND.clear();
        QUEUE.clear();
        visibleOres = List.of();
        visibleLava = List.of();
        nearestLava = -1;
        cooldown = 0;
        lastChunkX = Integer.MIN_VALUE;
        lastChunkZ = Integer.MIN_VALUE;
        ticks = 0;
        level = null;
    }

    public static void invalidate() {
        reset();
    }

    private static LevelChunk chunk(Minecraft mc, ChunkRef ref) {
        return mc.level.getChunkSource().getChunk(ref.x, ref.z, ChunkStatus.FULL, false) instanceof LevelChunk c ? c : null;
    }

    public static void tick(Minecraft mc) {
        Config cfg = Config.get();
        if (mc.level == null || mc.player == null || (!cfg.oreEsp && !cfg.lavaFinder)) {
            if (level != null) reset();
            return;
        }
        if (mc.level != level) {
            reset();
            level = mc.level;
        }

        ticks++;
        int playerChunkX = mc.player.getBlockX() >> 4;
        int playerChunkZ = mc.player.getBlockZ() >> 4;
        boolean movedChunk = playerChunkX != lastChunkX || playerChunkZ != lastChunkZ;
        int radius = Math.max(cfg.oreEsp ? cfg.oreRadius : 0, cfg.lavaFinder ? cfg.lavaRadius : 0);

        if (movedChunk) cooldown = 0;
        if (QUEUE.isEmpty() && cooldown <= 0) fillQueue(mc, radius);

        // Keep the work budget short. A single chunk scan is bounded vertically by the active radius.
        long deadline = System.nanoTime() + 1_500_000L;
        while (!QUEUE.isEmpty() && System.nanoTime() < deadline) {
            ChunkRef ref = QUEUE.poll();
            LevelChunk c = chunk(mc, ref);
            if (c == null) FOUND.remove(ref);
            else FOUND.put(ref, scan(mc, c, ref, cfg));
        }

        if (QUEUE.isEmpty() && cooldown > 0) cooldown--;
        if (ticks % 6 == 0) rebuild(mc, cfg);
        if (ticks % 5 == 0) findNearestLava(mc, cfg);
    }

    private static void fillQueue(Minecraft mc, int radius) {
        int px = mc.player.getBlockX() >> 4;
        int pz = mc.player.getBlockZ() >> 4;
        lastChunkX = px;
        lastChunkZ = pz;
        int r = Math.max(1, (radius + 15) >> 4);
        List<ChunkRef> refs = new ArrayList<>();
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) refs.add(new ChunkRef(px + x, pz + z));
        }
        refs.sort(Comparator.comparingInt(c -> (c.x - px) * (c.x - px) + (c.z - pz) * (c.z - pz)));
        QUEUE.addAll(refs);
        FOUND.keySet().retainAll(new HashSet<>(refs));
        cooldown = 24;
    }

    private static boolean wanted(BlockState state, Config cfg) {
        if (cfg.lavaFinder && state.getFluidState().is(FluidTags.LAVA)) return true;
        if (!cfg.oreEsp) return false;
        Ore ore = Ore.of(state.getBlock());
        return ore != null && Boolean.TRUE.equals(cfg.oreEnabled.get(ore.name()));
    }

    private static List<Hit> scan(Minecraft mc, LevelChunk chunk, ChunkRef ref, Config cfg) {
        List<Hit> out = new ArrayList<>();
        Set<LavaCell> seenLavaCells = new HashSet<>();
        LevelChunkSection[] sections = chunk.getSections();
        int scanRadius = Math.max(cfg.oreEsp ? cfg.oreRadius : 0, cfg.lavaFinder ? cfg.lavaRadius : 0);
        int lavaRadiusSqr = cfg.lavaRadius * cfg.lavaRadius;
        int px = mc.player.getBlockX();
        int py = mc.player.getBlockY();
        int pz = mc.player.getBlockZ();
        int lavaMarkers = 0;

        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            int baseY = (mc.level.getMinSectionY() + i) << 4;
            if (baseY > py + scanRadius || baseY + 15 < py - scanRadius) continue;
            if (section.hasOnlyAir() || !section.maybeHas(state -> wanted(state, cfg))) continue;

            for (int y = 0; y < 16; y++) {
                int worldY = baseY + y;
                if (Math.abs(worldY - py) > scanRadius) continue;
                for (int z = 0; z < 16; z++) {
                    int worldZ = (ref.z << 4) + z;
                    for (int x = 0; x < 16; x++) {
                        BlockState state = section.getBlockState(x, y, z);
                        if (!wanted(state, cfg)) continue;
                        int worldX = (ref.x << 4) + x;

                        if (state.getFluidState().is(FluidTags.LAVA)) {
                            if (!cfg.lavaFinder || lavaMarkers >= MAX_LAVA_PER_CHUNK) continue;
                            int dx = worldX - px;
                            int dy = worldY - py;
                            int dz = worldZ - pz;
                            if ((long) dx * dx + (long) dy * dy + (long) dz * dz > lavaRadiusSqr) continue;

                            // One representative marker per 8x8x8 cell instead of a box on every lava block.
                            LavaCell cell = new LavaCell(
                                    Math.floorDiv(worldX, LAVA_CELL_SIZE),
                                    Math.floorDiv(worldY, LAVA_CELL_SIZE),
                                    Math.floorDiv(worldZ, LAVA_CELL_SIZE));
                            if (seenLavaCells.add(cell)) {
                                out.add(new Hit(new BlockPos(worldX, worldY, worldZ), null));
                                lavaMarkers++;
                            }
                            continue;
                        }

                        if (cfg.oreEsp) {
                            Ore ore = Ore.of(state.getBlock());
                            if (ore != null && Boolean.TRUE.equals(cfg.oreEnabled.get(ore.name()))) {
                                out.add(new Hit(new BlockPos(worldX, worldY, worldZ), ore));
                            }
                        }
                    }
                }
            }
        }
        return out;
    }

    private static void rebuild(Minecraft mc, Config cfg) {
        BlockPos playerPos = mc.player.blockPosition();
        List<Hit> ores = new ArrayList<>();
        List<Hit> lavaCandidates = new ArrayList<>();

        FOUND.keySet().removeIf(ref -> chunk(mc, ref) == null);
        for (List<Hit> hits : FOUND.values()) {
            for (Hit hit : hits) {
                double distanceSqr = hit.pos.distSqr(playerPos);
                if (hit.isLava()) {
                    if (!cfg.lavaFinder || distanceSqr > (double) cfg.lavaRadius * cfg.lavaRadius) continue;
                    if (mc.level.getBlockState(hit.pos).getFluidState().is(FluidTags.LAVA)) lavaCandidates.add(hit);
                } else {
                    if (!cfg.oreEsp || distanceSqr > (double) cfg.oreRadius * cfg.oreRadius) continue;
                    BlockState current = mc.level.getBlockState(hit.pos);
                    if (Ore.of(current.getBlock()) == hit.ore) ores.add(hit);
                }
            }
        }

        ores.sort(Comparator.comparingDouble(hit -> hit.pos.distSqr(playerPos)));
        int oreLimit = Math.min(cfg.maxBoxes, ores.size());
        visibleOres = oreLimit == ores.size() ? ores : new ArrayList<>(ores.subList(0, oreLimit));

        // Sort by distance, then keep only a small number of spaced-out markers for each lava pool.
        lavaCandidates.sort(Comparator.comparingDouble(hit -> hit.pos.distSqr(playerPos)));
        List<Hit> sparse = new ArrayList<>();
        for (Hit candidate : lavaCandidates) {
            if (sparse.size() >= cfg.lavaMarkerLimit) break;
            boolean tooClose = false;
            for (Hit kept : sparse) {
                if (candidate.pos.distSqr(kept.pos) < LAVA_MARKER_SEPARATION_SQR) {
                    tooClose = true;
                    break;
                }
            }
            if (!tooClose) sparse.add(candidate);
        }
        visibleLava = sparse;
    }

    private static void findNearestLava(Minecraft mc, Config cfg) {
        nearestLava = -1;
        if (!cfg.lavaFinder || !cfg.lavaWarning) return;

        int radius = Math.min(cfg.lavaWarnDistance, cfg.lavaRadius);
        BlockPos origin = mc.player.blockPosition();
        double best = (double) radius * radius + 0.001;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    double distanceSqr = (double) x * x + (double) y * y + (double) z * z;
                    if (distanceSqr >= best) continue;
                    cursor.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                    if (mc.level.getBlockState(cursor).getFluidState().is(FluidTags.LAVA)) {
                        best = distanceSqr;
                        nearestLava = Math.sqrt(distanceSqr);
                    }
                }
            }
        }
    }

    public static void render() {
        Config cfg = Config.get();
        for (Hit hit : visibleOres) {
            if (!cfg.oreEsp || !Boolean.TRUE.equals(cfg.oreEnabled.get(hit.ore.name()))) continue;
            int rgb = cfg.oreColors.getOrDefault(hit.ore.name(), hit.ore.color) & 0xFFFFFF;
            Gizmos.cuboid(new AABB(hit.pos),
                    GizmoStyle.strokeAndFill(0xFF000000 | rgb, 1.6F, 0x26000000 | rgb)).setAlwaysOnTop();
        }

        if (cfg.lavaFinder) {
            int rgb = cfg.lavaColor & 0xFFFFFF;
            for (Hit hit : visibleLava) {
                // A small, subdued marker is easier on the eyes than a full bright cube per lava block.
                AABB marker = new AABB(
                        hit.pos.getX() + 0.24, hit.pos.getY() + 0.24, hit.pos.getZ() + 0.24,
                        hit.pos.getX() + 0.76, hit.pos.getY() + 0.76, hit.pos.getZ() + 0.76);
                Gizmos.cuboid(marker,
                        GizmoStyle.strokeAndFill(0xA0000000 | rgb, 1.0F, 0x14000000 | rgb)).setAlwaysOnTop();
            }
        }
    }
}
