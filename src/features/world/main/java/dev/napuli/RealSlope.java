package dev.napuli;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The optional continuous surface of the 1:1 city. Outside LEVELS, blocks and slabs keep
 * their own collision shapes, and Minecraft handles movement and shadows normally.
 */
public final class RealSlope {
    private RealSlope() {}
    /** the worlds that have this ground; game tests that draw a piece of the city elsewhere add theirs */
    static final Set<ResourceKey<Level>> LEVELS = ConcurrentHashMap.newKeySet();
    static { if (RealNaples.SMOOTH) LEVELS.add(NapoliMap.LEVEL); }

    // ------------------------------------------------------------------ the surface
    private static final int REACH = 6, SIDE = 16 + 2 * REACH, SLOTS = 4096;
    /** corners: the four corners of each cell, world height; NaN where the ground is not a slope (buildings, stairs, sea, pitches) */
    private record Patch(long key, float[] corners) {}
    private static final AtomicReferenceArray<Patch> PATCHES = new AtomicReferenceArray<>(SLOTS);

    private static Patch patch(int cx, int cz) {
        long key = ChunkPos.pack(cx, cz);
        int slot = (cx & 63) << 6 | cz & 63;
        var p = PATCHES.get(slot);
        if (p == null || p.key != key) PATCHES.set(slot, p = new Patch(key, compute(cx << 4, cz << 4)));
        return p;
    }

    /** metres above the sea that the blocks of this cell suggest; NaN where one does not walk on a slope */
    private static float walk(RealMap map, int x, int z) {
        if (!map.inside(x, z) || map.buildingId(x, z) != 0) return Float.NaN;
        int s = map.surface(x, z);
        return switch (s) {
            case RealMap.SEA, RealMap.STEPS, RealMap.POOL, RealMap.PITCH, RealMap.SAND, RealMap.TRACK -> Float.NaN;
            default -> map.ground(x, z) + (RealNaplesGenerator.halfStep(map, x, z, s) ? .5f : 0);
        };
    }

    private static float[] compute(int x0, int z0) {
        var map = RealMap.get();
        float[] w = new float[SIDE * SIDE], out = new float[256 * 4];
        for (int i = 0; i < SIDE; i++) for (int k = 0; k < SIDE; k++) w[i * SIDE + k] = walk(map, x0 + i - REACH, z0 + k - REACH);
        java.util.Arrays.fill(out, Float.NaN);
        int n = 2 * REACH;
        var seen = new boolean[n * n];
        var queue = new int[n * n];
        for (int cx = 0; cx <= 16; cx++) for (int cz = 0; cz <= 16; cz++) {
            int done = 0;
            for (int cell = 0; cell < 4; cell++) {
                // the four cells that share this corner of the grid
                int a = REACH - 1 + (cell & 1), b = REACH - 1 + (cell >> 1);
                if ((done & 1 << cell) != 0 || Float.isNaN(w[(cx + a) * SIDE + cz + b])) continue;
                float mean = mean(w, cx, cz, a * n + b, seen, queue);
                for (int other = cell; other < 4; other++) {
                    int oa = REACH - 1 + (other & 1), ob = REACH - 1 + (other >> 1), x = cx - 1 + (other & 1), z = cz - 1 + (other >> 1);
                    if (!seen[oa * n + ob]) continue;
                    done |= 1 << other;
                    if (x < 0 || z < 0 || x > 15 || z > 15) continue;
                    float own = w[(cx + oa) * SIDE + cz + ob];
                    // never below the foot of the half step, never more than a step above the block
                    float foot = own - (float) Math.floor(own) > .1f ? own - .48f : own - .8f;
                    out[(x << 4 | z) << 2 | (1 - (other & 1)) | (1 - (other >> 1)) << 1] = RealNaplesGenerator.SEA + 1 + Math.clamp(mean, foot, own + .95f);
                }
            }
        }
        return out;
    }

    /**
     * Mean of the cells around a corner, the near ones counting more. Only the ground one can walk to from the own cell counts, so a
     * retaining wall stays a wall; every cell of the same slope finds the same answer.
     */
    private static float mean(float[] w, int cx, int cz, int start, boolean[] seen, int[] queue) {
        int n = 2 * REACH, head = 0, tail = 0;
        java.util.Arrays.fill(seen, false);
        seen[start] = true; queue[tail++] = start;
        float sum = 0, total = 0;
        while (head < tail) {
            int c = queue[head++], a = c / n, b = c % n;
            float here = w[(cx + a) * SIDE + cz + b];
            float weight = (REACH + .5f - Math.abs(a - REACH + .5f)) * (REACH + .5f - Math.abs(b - REACH + .5f));
            sum += here * weight; total += weight;
            for (int d = 0; d < 4; d++) {
                int e = a + (d == 0 ? 1 : d == 1 ? -1 : 0), f = b + (d == 2 ? 1 : d == 3 ? -1 : 0);
                if (e < 0 || f < 0 || e >= n || f >= n || seen[e * n + f]) continue;
                float there = w[(cx + e) * SIDE + cz + f];
                if (Float.isNaN(there) || Math.abs(there - here) > 1.01f) continue;
                seen[e * n + f] = true; queue[tail++] = e * n + f;
            }
        }
        return sum / total;
    }

    /** world height of one corner of a cell (bit 0 = east, bit 1 = south), NaN where there is no slope */
    static float corner(int x, int z, int i) { return patch(x >> 4, z >> 4).corners[((x & 15) << 4 | z & 15) << 2 | i]; }

    /** world height of the ground at an exact point, NaN where it is not part of the slopes */
    public static double height(double x, double z) {
        int bx = Mth.floor(x), bz = Mth.floor(z);
        return inside(bx, bz, x - bx, z - bz);
    }

    /** Ground for camera and actor placement on the surveyed streets, before the chunks are loaded. */
    static double streetHeight(double x, double z) {
        return RealNaples.SMOOTH ? height(x, z)
                : RealNaplesGenerator.SEA + 1 + walk(RealMap.get(), Mth.floor(x), Mth.floor(z));
    }
    private static double inside(int bx, int bz, double fx, double fz) {
        var c = patch(bx >> 4, bz >> 4).corners;
        int i = ((bx & 15) << 4 | bz & 15) << 2;
        return (c[i] * (1 - fx) + c[i + 1] * fx) * (1 - fz) + (c[i + 2] * (1 - fx) + c[i + 3] * fx) * fz;
    }

    /** the topmost paving block of the cell: the half step where there is one */
    static int top(RealMap map, int x, int z) {
        return RealNaplesGenerator.SEA + map.ground(x, z) + (RealNaplesGenerator.halfStep(map, x, z, map.surface(x, z)) ? 1 : 0);
    }

    /** the block that carries the surface in this column: the half step, or the block under it where a post or a trunk has taken its place */
    static int carrier(BlockGetter level, int x, int z) {
        if (Float.isNaN(corner(x, z, 0))) return Integer.MIN_VALUE;
        int top = top(RealMap.get(), x, z);
        var at = new BlockPos.MutableBlockPos(x, top, z);
        if (level.getBlockState(at).getBlock() instanceof RealGround.Sloped) return top;
        return level.getBlockState(at.setY(top - 1)).getBlock() instanceof RealGround.Sloped ? top - 1 : Integer.MIN_VALUE;
    }

    /** the four corners seen from the foot of the block at y; null when this is not the block that carries the surface */
    static float[] bend(BlockGetter level, int x, int y, int z) {
        if (Float.isNaN(corner(x, z, 0))) return null;
        int top = top(RealMap.get(), x, z);
        // only what is near can be read while a section is drawn
        if (y != top && y != top - 1 || carrier(level, x, z) != y) return null;
        return new float[] {corner(x, z, 0) - y, corner(x, z, 1) - y, corner(x, z, 2) - y, corner(x, z, 3) - y};
    }

    // ------------------------------------------------------------------ standing and moving on it
    /** the same, where the paving is still in place and not more than `reach` away from y */
    static double ground(Level level, double x, double z, double y, double reach) {
        if (!LEVELS.contains(level.dimension())) return Double.NaN;
        double h = height(x, z);
        if (Double.isNaN(h) || Math.abs(h - y) > reach) return Double.NaN;
        int bx = Mth.floor(x), bz = Mth.floor(z);
        return level.hasChunkAt(new BlockPos(bx, 0, bz)) && carrier(level, bx, bz) != Integer.MIN_VALUE ? h : Double.NaN;
    }

    public static boolean here(Level level) { return LEVELS.contains(level.dimension()); }

    /** is the entity standing on the slopes? */
    public static boolean grounded(Entity entity) { return !Double.isNaN(ground(entity.level(), entity.getX(), entity.getZ(), entity.getY(), .7)); }

    private static double reach(Entity entity) { return entity.getBbWidth() * .65 + .12; }

    private static final VoxelShape[] TOPS = new VoxelShape[129];
    static { TOPS[0] = Shapes.empty(); for (int i = 1; i < TOPS.length; i++) TOPS[i] = i == 64 ? Shapes.block() : Shapes.box(0, 0, 0, 1, i / 64.0, 1); }

    /**
     * What the paving is for this entity. It carries whoever comes from above at the true height, and never stands in the way of who is
     * already on the slope: `follow` takes feet and wheels along it. Null for everything that asks without being there (paths, placing).
     */
    static VoxelShape shape(BlockGetter level, BlockPos pos, CollisionContext context) {
        if (!(level instanceof Level l) || !(context instanceof EntityCollisionContext c) || c.getEntity() == null || !LEVELS.contains(l.dimension())) return null;
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        if (Float.isNaN(corner(x, z, 0))) return null;
        int under = top(RealMap.get(), x, z) - y;
        if (under != 0 && under != 1) return null;
        var e = c.getEntity();
        double h = inside(x, z, Math.clamp(e.getX() - x, 0, 1), Math.clamp(e.getZ() - z, 0, 1));
        if (e.getY() < h && e.getY() > h - reach(e)) h = e.getY();
        return TOPS[Math.clamp((int) Math.floor((h - y) * 64 + 1e-6), 0, under == 1 ? 64 : TOPS.length - 1)];
    }

    /** Puts the end of a step on the slope: up without jumps, down without hops. `want` is what was asked, `got` what the blocks allowed. */
    public static Vec3 follow(Entity entity, Vec3 want, Vec3 got) {
        if (want.y > 0 || !LEVELS.contains(entity.level().dimension())) return got;
        double x = entity.getX() + got.x, y = entity.getY(), z = entity.getZ() + got.z, to = y + got.y;
        double h = ground(entity.level(), x, z, to, 1.3);
        if (Double.isNaN(h) || h == to) return got;
        if (to > h) {
            boolean landed = entity.onGround() || want.y < 0 && got.y != want.y;
            if (!landed || to - h > .8 || carried(entity, x, z, h, to)) return got;
        }
        return new Vec3(got.x, h - y, got.z);
    }

    /** something that is not the ground holds the entity up: a bench, a sill, another car */
    private static boolean carried(Entity entity, double x, double z, double h, double to) {
        var box = entity.getBoundingBox();
        var under = new AABB(box.minX + x - entity.getX() + .001, h + .002, box.minZ + z - entity.getZ() + .001, box.maxX + x - entity.getX() - .001, to - .002, box.maxZ + z - entity.getZ() - .001);
        if (under.maxY <= under.minY) return false;
        return blocked(entity.level(), entity, under) || !entity.level().getEntityCollisions(entity, under).isEmpty();
    }

    /** is there anything but the ground itself in this space? For all who look ahead with boxes standing on whole blocks. */
    static boolean blocked(Level level, Entity entity, AABB box) {
        if (!LEVELS.contains(level.dimension())) return level.getBlockCollisions(entity, box).iterator().hasNext();
        var map = RealMap.get();
        var all = new BlockCollisions<>(level, entity, box, false, (pos, shape) -> terrain(map, pos.getX(), pos.getY(), pos.getZ(), box));
        while (all.hasNext()) if (!all.next()) return true;
        return false;
    }
    /** moved there, does it touch nothing but the ground it is walking on? */
    public static boolean onlyGround(Entity entity, double x, double y, double z) {
        var level = entity.level(); if (!LEVELS.contains(level.dimension()) || Double.isNaN(ground(level, x, z, y, .3))) return false;
        var box = entity.getBoundingBox().move(x - entity.getX(), y - entity.getY(), z - entity.getZ()).deflate(1e-5); return !blocked(level, entity, box) && level.getEntityCollisions(entity, box).isEmpty();
    }
    /** part of a slope that meets the foot of the box; ground that stands up beside it as a wall is not */
    private static boolean terrain(RealMap map, int x, int y, int z, AABB box) {
        if (Float.isNaN(corner(x, z, 0)) || y > top(map, x, z)) return false;
        double cx = (box.minX + box.maxX) / 2, cz = (box.minZ + box.maxZ) / 2, half = Math.max(box.getXsize(), box.getZsize()) / 2;
        return inside(x, z, Math.clamp(cx - x, 0, 1), Math.clamp(cz - z, 0, 1)) <= box.minY + 1.05 + Math.min(.6, half * .3);
    }

    /** room for an entity about to appear where it has been placed */
    static boolean room(Level level, Entity entity) { return room(level, entity, entity.getBoundingBox()); }
    static boolean room(Level level, Entity entity, AABB box) {
        return !blocked(level, entity, box.deflate(1e-7)) && level.getEntityCollisions(entity, box).isEmpty() && (entity == null || level.getWorldBorder().isWithinBounds(box));
    }

    /** where one stands on the paving of this column, for those who plan a walk cell by cell; the same place where there is no slope */
    static BlockPos stand(Level level, BlockPos at) {
        if (!level.hasChunkAt(at)) return at;
        if (!here(level)) {
            // The navigator uses the empty cell over a slab. Entity feet are in its upper half.
            return RealGround.pavingStep(level.getBlockState(at)) ? at.above() : at;
        }
        int top = carrier(level, at.getX(), at.getZ()) + 1;
        return Math.abs(top - at.getY()) == 1 ? at.atY(top) : at;
    }
    /** do the surfaces of two neighbouring cells meet at their common edge, so that one walks from one to the other without a stair? */
    static boolean joined(Level level, BlockPos from, BlockPos to) {
        if (!here(level)) {
            if (Math.abs(from.getY() - to.getY()) != 1) return false;
            var upper = (from.getY() > to.getY() ? from : to).below();
            var lower = (from.getY() > to.getY() ? to : from).below();
            return level.hasChunkAt(upper) && level.hasChunkAt(lower) && RealGround.pavingStep(level.getBlockState(upper))
                    && level.getBlockState(lower).isFaceSturdy(level, lower, Direction.UP);
        }
        double x = (from.getX() + to.getX() + 1) / 2.0, z = (from.getZ() + to.getZ() + 1) / 2.0, dx = (to.getX() - from.getX()) * .01, dz = (to.getZ() - from.getZ()) * .01;
        return Math.abs(edge(level, from, x - dx, z - dz) - edge(level, to, x + dx, z + dz)) <= .6;
    }
    private static double edge(Level level, BlockPos at, double x, double z) {
        return carrier(level, at.getX(), at.getZ()) + 1 == at.getY() ? height(x, z) : at.getY();
    }

    /** the cell above the paving, where the plans of the city look for who walks there */
    static BlockPos feet(Entity entity, BlockPos at) {
        if (!LEVELS.contains(entity.level().dimension()) || Float.isNaN(corner(at.getX(), at.getZ(), 0))) return at;
        int feet = RealNaplesGenerator.SEA + RealMap.get().ground(at.getX(), at.getZ()) + 1;
        return at.getY() == feet || Math.abs(entity.getY() - height(entity.getX(), entity.getZ())) > .3 ? at : at.atY(feet);
    }

    // ------------------------------------------------------------------ vehicles lean on their four wheels
    /** pitch: nose up, roll: the +x side up (both in radians); lift: the middle of the wheels above the position */
    public record Lean(float pitch, float roll, float lift) {
        public static final Lean LEVEL = new Lean(0, 0, 0);
        /** a point of the body, x to the side, z forward */
        public Vec3 apply(Vec3 p) {
            if (this == LEVEL) return p;
            double cr = Math.cos(roll), sr = Math.sin(roll), cp = Math.cos(pitch), sp = Math.sin(pitch);
            double x = p.x * cr - p.y * sr, y = p.x * sr + p.y * cr;
            return new Vec3(x, y * cp + p.z * sp + lift, p.z * cp - y * sp);
        }
    }
    public static Lean lean(Level level, Vec3 at, float yaw, double halfWidth, double halfLength) {
        if (!LEVELS.contains(level.dimension()) || Double.isNaN(ground(level, at.x, at.z, at.y, 1.2))) return Lean.LEVEL;
        double[] h = new double[4];
        for (int i = 0; i < 4; i++) {
            var p = VehicleCabin.world(at, yaw, new Vec3(i % 2 == 0 ? -halfWidth : halfWidth, 0, i < 2 ? halfLength : -halfLength));
            double v = height(p.x, p.z);
            h[i] = Double.isNaN(v) || Math.abs(v - at.y) > halfLength * .9 + .6 ? at.y : v;
        }
        double pitch = Math.atan2((h[0] + h[1] - h[2] - h[3]) / 2, halfLength * 2), roll = Math.atan2((h[1] + h[3] - h[0] - h[2]) / 2, halfWidth * 2);
        return new Lean((float) Math.clamp(pitch, -.6, .6), (float) Math.clamp(roll, -.4, .4), (float) ((h[0] + h[1] + h[2] + h[3]) / 4 - at.y));
    }
}
