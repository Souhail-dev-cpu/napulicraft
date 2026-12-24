package dev.napuli;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.*;
import java.util.function.ToIntBiFunction;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** The real street graph of Naples (OpenStreetMap): no world or chunk reads. One network for people on foot, one for cars. */
final class CityRoutes {
    private static final int CAR = 1, WIDE = 2, STEPS = 4, NO_FOOT = 8, TUNNEL = 32, CELL = 64;
    record Node(int id, int x, int z) {
        BlockPos position() { return CityRoutes.position(id); }
        /** metres from here to the nearest wall, lamp post or step */
        double clear() { return (Graph.CLEAR[id] & 255) / 4d; }
    }

    /** where the feet are in the street at this point */
    static BlockPos street(int x, int z) { return new BlockPos(x, RealNaplesGenerator.street(RealMap.get(), x, z) + 1, z); }

    private static boolean overPitch(int x1, int z1, int x2, int z2) {
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(z2 - z1)) / 2 + 1;
        for (int i = 0; i <= steps; i++) if (RealGrounds.pitch(x1 + (x2 - x1) * i / steps, z1 + (z2 - z1) * i / steps)) return true;
        return false;
    }

    private static final class Graph {
        static final short[] X, Z;
        /** edges of node n: first[n] .. first[n + 1] in to / flags / length */
        static final int[] FIRST, TO;
        static final byte[] FLAGS;
        /** height of the paving and free space around, measured beforehand by tools/real-map/quote.mjs */
        static final short[] HEIGHT;
        static final byte[] CLEAR;
        static final Network WALK, DRIVE;
        static {
            try (var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Objects.requireNonNull(CityRoutes.class.getResourceAsStream("/data/napuli/real_map/strade.gz")))))) {
                if (in.readInt() != 0x53545231) throw new IOException("Unknown street table");
                int nodes = in.readInt(), edges = in.readInt();
                X = new short[nodes]; Z = new short[nodes];
                for (int i = 0; i < nodes; i++) { X[i] = in.readShort(); Z[i] = in.readShort(); }
                int[] a = new int[edges], b = new int[edges];
                var flags = new byte[edges];
                FIRST = new int[nodes + 1];
                for (int i = 0; i < edges; i++) { a[i] = in.readInt(); b[i] = in.readInt(); flags[i] = in.readByte(); if (overPitch(X[a[i]], Z[a[i]], X[b[i]], Z[b[i]])) flags[i] &= ~CAR; FIRST[a[i] + 1]++; FIRST[b[i] + 1]++; }
                for (int i = 0; i < nodes; i++) FIRST[i + 1] += FIRST[i];
                TO = new int[edges * 2]; FLAGS = new byte[edges * 2];
                int[] at = Arrays.copyOf(FIRST, nodes);
                for (int i = 0; i < edges; i++) {
                    TO[at[a[i]]] = b[i]; FLAGS[at[a[i]]++] = flags[i];
                    TO[at[b[i]]] = a[i]; FLAGS[at[b[i]]++] = flags[i];
                }
            } catch (IOException e) { throw new UncheckedIOException(e); }
            try (var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Objects.requireNonNull(CityRoutes.class.getResourceAsStream("/data/napuli/real_map/quote.gz")))))) {
                if (in.readInt() != 0x51554f54 || in.readInt() != X.length) throw new IOException("The heights do not belong to these streets");
                HEIGHT = new short[X.length];
                for (int i = 0; i < HEIGHT.length; i++) HEIGHT[i] = in.readShort();
                CLEAR = in.readNBytes(X.length);
                for (int i = 0; i < X.length; i++) {
                    if ((CLEAR[i] & 128) != 0) CLEAR[i] &= 127;
                    else HEIGHT[i] = (short) RealGrounds.level(X[i], Z[i], RealMap.roadHeight(X[i], Z[i], HEIGHT[i]));
                }
                // Do not lead a driver into a service bore that could not be built.
                for (int i = 0; i < X.length; i++) for (int e = FIRST[i]; e < FIRST[i+1]; e++) {
                    if ((FLAGS[e] & TUNNEL) != 0 && Math.abs(HEIGHT[i]-HEIGHT[TO[e]]) > 1+length(i,TO[e])*.5)
                        FLAGS[e] &= ~CAR;
                }
            } catch (IOException e) { throw new UncheckedIOException(e); }
            WALK = new Network(0);
            DRIVE = new Network(CAR);
        }
    }

    /** the largest connected part of the streets that have the wanted quality */
    private static final class Network {
        final int wanted;
        final BitSet main = new BitSet();
        final Long2ObjectOpenHashMap<IntArrayList> cells = new Long2ObjectOpenHashMap<>();
        /** for each destination the next node from every node already on a known route */
        final LinkedHashMap<Integer, Int2IntOpenHashMap> known = new LinkedHashMap<>(128, .75f, true);
        Network(int wanted) {
            this.wanted = wanted;
            var seen = new BitSet();
            var best = new IntArrayList();
            for (int s = 0; s < Graph.X.length; s++) {
                if (seen.get(s)) continue;
                seen.set(s);
                var part = new IntArrayList();
                part.add(s);
                for (int i = 0; i < part.size(); i++) {
                    int n = part.getInt(i);
                    for (int e = Graph.FIRST[n]; e < Graph.FIRST[n + 1]; e++)
                        if (open(e) && !seen.get(Graph.TO[e])) { seen.set(Graph.TO[e]); part.add(Graph.TO[e]); }
                }
                if (part.size() > best.size()) best = part;
            }
            for (int n : best) {
                main.set(n);
                cells.computeIfAbsent(cell(Math.floorDiv(Graph.X[n], CELL), Math.floorDiv(Graph.Z[n], CELL)), k -> new IntArrayList()).add(n);
            }
        }
        boolean open(int edge) { return wanted == 0 ? (Graph.FLAGS[edge] & NO_FOOT) == 0 : (Graph.FLAGS[edge] & wanted) == wanted; }

        int nearest(BlockPos p) {
            int x = p.getX(), z = p.getZ();
            x = Math.clamp(x, -8192, 7168); z = Math.clamp(z, -8192, 5120);        // from outside the map one enters at its edge
            int cx = Math.floorDiv(x, CELL), cz = Math.floorDiv(z, CELL), best = -1;
            long near = Long.MAX_VALUE;
            for (int r = 0; r < 400; r++) {
                // everything beyond ring r is at least r - 1 cells away
                if (best >= 0 && near <= (long) (r - 1) * CELL * (r - 1) * CELL && r > 0) break;
                for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j += Math.abs(i) == r || r == 0 ? 1 : 2 * r) {
                    var list = cells.get(cell(cx + i, cz + j));
                    if (list == null) continue;
                    for (int k = 0; k < list.size(); k++) {
                        int n = list.getInt(k);
                        long dx = Graph.X[n] - x, dz = Graph.Z[n] - z, d = dx * dx + dz * dz;
                        if (wanted == CAR && p.getY() != 0) {
                            long dy = Math.max(0, Math.abs((long) Graph.HEIGHT[n] + RealNaplesGenerator.SEA + 1 - p.getY()) - 2);
                            d += dy * dy;
                        }
                        if (d < near || d == near && n < best) { near = d; best = n; }
                    }
                }
            }
            return best;
        }

        int[] route(int start, int end, ToIntBiFunction<BlockPos, BlockPos> delay) {
            if (delay != null) return search(start, end, delay);
            synchronized (known) {
                var next = known.computeIfAbsent(end, k -> { var m = new Int2IntOpenHashMap(); m.defaultReturnValue(-1); return m; });
                if (known.size() > 512) known.pollFirstEntry();
                if (start != end && !next.containsKey(start)) {
                    var found = search(start, end, null);
                    for (int i = 0; i + 1 < found.length; i++) next.put(found[i], found[i + 1]);
                    if (found.length == 0) return found;
                }
                var all = new IntArrayList();
                for (int n = start; n >= 0 && all.size() < 20000; n = n == end ? -1 : next.get(n)) all.add(n);
                return all.toIntArray();
            }
        }

        private int[] search(int start, int end, ToIntBiFunction<BlockPos, BlockPos> delay) {
            record Cost(int node, float time, float estimate) {}
            var open = new PriorityQueue<Cost>((a, b) -> Float.compare(a.estimate, b.estimate));
            var times = new it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap();
            times.defaultReturnValue(Float.MAX_VALUE);
            var previous = new Int2IntOpenHashMap();
            previous.defaultReturnValue(-1);
            times.put(start, 0);
            open.add(new Cost(start, 0, 0));
            while (!open.isEmpty()) {
                var cost = open.remove();
                int at = cost.node;
                if (cost.time != times.get(at)) continue;
                if (at == end) break;
                for (int e = Graph.FIRST[at]; e < Graph.FIRST[at + 1]; e++) {
                    if (!open(e)) continue;
                    int next = Graph.TO[e];
                    float time = cost.time + length(at, next) * (wanted == 0 ? (Graph.FLAGS[e] & STEPS) != 0 ? 1.3f : 1 : narrow(next));
                    if (delay != null) time += delay.applyAsInt(position(at), position(next));
                    if (time >= times.get(next)) continue;
                    times.put(next, time);
                    previous.put(next, at);
                    open.add(new Cost(next, time, time + length(next, end)));
                }
            }
            if (!times.containsKey(end)) return new int[0];
            var reversed = new IntArrayList();
            for (int n = end; n >= 0; n = previous.get(n)) reversed.add(n);
            var result = reversed.toIntArray();
            for (int i = 0, j = result.length - 1; i < j; i++, j--) { int t = result[i]; result[i] = result[j]; result[j] = t; }
            return result;
        }
    }

    private static long cell(int x, int z) { return (long) x << 32 | z & 0xffffffffL; }
    private static float length(int a, int b) { return (float) Math.hypot(Graph.X[a] - Graph.X[b], Graph.Z[a] - Graph.Z[b]); }
    /** cars would rather not squeeze through an alley */
    private static float narrow(int n) { int c = Graph.CLEAR[n] & 255; return c < 7 ? 4 : c < 11 ? 1.8f : 1; }
    private static BlockPos position(int n) { return new BlockPos(Graph.X[n], RealNaplesGenerator.SEA + Graph.HEIGHT[n] + 1, Graph.Z[n]); }
    private static Node node(int n) { return new Node(n, Graph.X[n], Graph.Z[n]); }
    private static List<BlockPos> positions(int[] nodes) {
        var all = new BlockPos[nodes.length];
        for (int i = 0; i < nodes.length; i++) all[i] = position(nodes[i]);
        return List.of(all);
    }

    static Node nearest(BlockPos p) { return node(Graph.WALK.nearest(p)); }
    /** the nearest point of a street open to cars */
    static Node nearestRoad(BlockPos p) { return node(Graph.DRIVE.nearest(p)); }
    /** the nearby points of the streets open to cars */
    static List<Node> roads(BlockPos p, int radius) {
        var found = new ArrayList<Node>();
        int r = radius / CELL + 1, cx = Math.floorDiv(p.getX(), CELL), cz = Math.floorDiv(p.getZ(), CELL);
        for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) {
            var list = Graph.DRIVE.cells.get(cell(cx + i, cz + j));
            if (list != null) for (int n : list) if (Math.hypot(Graph.X[n] - p.getX(), Graph.Z[n] - p.getZ()) <= radius) found.add(node(n));
        }
        return found;
    }
    static List<Node> neighbours(Node at) { return neighbours(at,Graph.DRIVE); }
    static List<Node> onFoot(Node at) { return neighbours(at,Graph.WALK); }
    private static List<Node> neighbours(Node at, Network network) {
        var all = new ArrayList<Node>();
        for (int e = Graph.FIRST[at.id()]; e < Graph.FIRST[at.id() + 1]; e++) if (network.open(e)) all.add(node(Graph.TO[e]));
        return all;
    }
    /** two lanes or more */
    static boolean wide(Node a, Node b) {
        for (int e = Graph.FIRST[a.id()]; e < Graph.FIRST[a.id() + 1]; e++) if (Graph.TO[e] == b.id()) return (Graph.FLAGS[e] & WIDE) != 0;
        return false;
    }

    /** along the streets on foot */
    static List<BlockPos> between(BlockPos from, BlockPos to) {
        return positions(Graph.WALK.route(nearest(from).id(), nearest(to).id(), null));
    }
    static List<Node> driveNodes(BlockPos from, BlockPos to) {
        var all = new ArrayList<Node>();
        for (int n : Graph.DRIVE.route(nearestRoad(from).id(), nearestRoad(to).id(), null)) all.add(node(n));
        return all;
    }
    /** the stretch a vehicle is driving along, from the point behind it to the one ahead; null when it stands beside the street */
    private static Node[] stretch(Entity vehicle) {
        var at = vehicle.position();
        var heading = Vec3.directionFromRotation(0, vehicle.getYRot());
        Node[] best = null;
        double near = 6 * 6;
        for (var a : roads(vehicle.blockPosition(), 48)) for (var b : neighbours(a)) {
            double dx = b.x() - a.x(), dz = b.z() - a.z(), length = Math.hypot(dx, dz), px = at.x - a.x() - .5, pz = at.z - a.z() - .5;
            if (length < .5 || heading.x * dx + heading.z * dz < length * .5) continue;
            double t = Math.clamp((px * dx + pz * dz) / (length * length), 0, 1), far = Math.pow(px - dx * t, 2) + Math.pow(pz - dz * t, 2);
            double y = RealNaplesGenerator.SEA + 1 + Graph.HEIGHT[a.id()] * (1-t) + Graph.HEIGHT[b.id()] * t;
            far += Math.pow(Math.max(0, Math.abs(at.y-y)-2),2);
            if (far < near) { near = far; best = new Node[]{a, b}; }
        }
        return best;
    }
    /** the route of a vehicle on its way: it goes on along its own carriageway, even where the opposite one is nearer */
    static List<Node> driveNodes(Entity vehicle, BlockPos to, ToIntBiFunction<BlockPos, BlockPos> delay) {
        int end = nearestRoad(to).id();
        var stretch = stretch(vehicle);
        var nodes = Graph.DRIVE.route(stretch == null ? nearestRoad(vehicle.blockPosition()).id() : stretch[1].id(), end, delay);
        var all = new ArrayList<Node>();
        for (int n : nodes) all.add(node(n));
        if (stretch == null || all.isEmpty()) return all;
        if (all.size() > 1 && all.get(1).id() == stretch[0].id()) all.removeFirst();
        else all.addFirst(stretch[0]);
        return all;
    }
    /** what lies ahead of a vehicle on its way; empty as for the streets between two places */
    static List<BlockPos> streets(Entity vehicle, BlockPos to, ToIntBiFunction<BlockPos, BlockPos> delay) {
        var route = driveNodes(vehicle, to, delay).stream().map(Node::position).toList();
        return route.size() < 2 || route.getFirst().distSqr(vehicle.blockPosition()) > 96 * 96 || route.getLast().distSqr(to) > 96 * 96 ? List.of() : route;
    }
    /** along the streets open to cars */
    static List<BlockPos> drive(BlockPos from, BlockPos to) {
        return positions(Graph.DRIVE.route(nearestRoad(from).id(), nearestRoad(to).id(), null));
    }
    /** the streets to drive along, empty when nothing can be driven or an end is far from every road */
    static List<BlockPos> streets(BlockPos from, BlockPos to, ToIntBiFunction<BlockPos, BlockPos> delay) {
        var route = delay == null ? drive(from, to) : drive(from, to, delay);
        return route.size() < 2 || route.getFirst().distSqr(from) > 96 * 96 || route.getLast().distSqr(to) > 96 * 96 ? List.of() : route;
    }
    static List<BlockPos> drive(BlockPos from, BlockPos to, ToIntBiFunction<BlockPos, BlockPos> delay) {
        return positions(Graph.DRIVE.route(nearestRoad(from).id(), nearestRoad(to).id(), delay));
    }
    /** door to door, stairs included */
    static List<BlockPos> walk(BlockPos from, BlockPos to) { return RealWay.whole(from, to); }
    private CityRoutes() {}
}
