package io.github.lvedy114.minecolonies.prosperity.housing;

import com.minecolonies.api.blocks.AbstractBlockHut;
import io.github.lvedy114.minecolonies.prosperity.api.core.ManagedArea;
import io.github.lvedy114.minecolonies.prosperity.config.ProsperityConfig;
import io.github.lvedy114.minecolonies.prosperity.core.RoomSeal;
import io.github.lvedy114.minecolonies.prosperity.housing.RoomReport.Part;
import io.github.lvedy114.minecolonies.prosperity.housing.RoomReport.State;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;

/** Find a complete room first. The management box only filters the final, unique block positions. */
public final class RoomScanner {
    private static final Direction[] SIDES = Direction.values();
    private static final List<Direction> AXES = List.of(Direction.EAST, Direction.UP, Direction.SOUTH);

    private record Step(BlockPos pos, Step previous) {}
    private BlockPos gap;
    private final ServerLevel world;
    private final int limit = ProsperityConfig.ROOM_LIMIT.get();
    private final Set<BlockPos> space = new HashSet<>();
    private final Set<BlockPos> surfaces = new HashSet<>();

    private RoomScanner(ServerLevel world) { this.world = world; }

    public static RoomReport inspect(ServerLevel world, BlockPos origin, ManagedArea area) {
        var room = new RoomScanner(world);
        var state = room.explore(origin);
        if (state == State.OPEN) return new RoomReport(state, List.of(), room.gap);
        if (state != State.ENCLOSED) return RoomReport.empty(state);
        if (!room.includeFurniture()) return RoomReport.empty(State.TOO_LARGE);
        return room.count(area);
    }

    private State explore(BlockPos origin) {
        if (!world.isLoaded(origin)) return State.UNLOADED;
        var queue = new ArrayDeque<Step>();
        space.add(origin);
        queue.add(new Step(origin, null));
        boolean missing = false;
        while (!queue.isEmpty()) {
            var step = queue.remove();
            var pos = step.pos;
            // Glass transmits skylight and seals have no collision. Both are part of the world surface.
            if (world.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()) <= pos.getY()) {
                gap = opening(step);
                return State.OPEN;
            }
            for (var side : SIDES) {
                var next = pos.relative(side);
                if (space.contains(next) || surfaces.contains(next)) continue;
                if (world.isOutsideBuildHeight(next)) {
                    gap = pos;
                    return State.OPEN;
                }
                if (!world.isLoaded(next)) {
                    missing = true;
                } else if (passable(next, world.getBlockState(next))) {
                    if (space.size() >= limit) return State.TOO_LARGE;
                    space.add(next);
                    queue.add(new Step(next, step));
                } else {
                    surfaces.add(next);
                }
            }
        }
        if (missing) return State.UNLOADED;
        return space.size() > 1 ? State.ENCLOSED : State.BLOCKED;
    }

    // Follow the first escape route back to its tightest cross-section. For an open sky
    // column, also check the height of adjacent roof blocks above the walkable space.
    private BlockPos opening(Step exit) {
        var best = exit.pos;
        int score = 0;
        for (var step = exit; step.previous != null; step = step.previous) {
            var pos = step.pos;
            if (world.getBlockState(pos).getOptionalValue(BlockStateProperties.OPEN).orElse(false)) return pos;
            var axis = Direction.getNearest(pos.getX() - step.previous.pos.getX(),
                    pos.getY() - step.previous.pos.getY(), pos.getZ() - step.previous.pos.getZ()).getAxis();
            int sides = solidSides(pos, axis);
            if (sides > score) {
                best = pos;
                score = sides;
            }
        }
        int top = exit.pos.getY();
        for (var side : Direction.Plane.HORIZONTAL) {
            var adjacent = exit.pos.relative(side);
            if (world.isLoaded(adjacent)) top = Math.max(top, world.getHeight(Heightmap.Types.WORLD_SURFACE,
                    adjacent.getX(), adjacent.getZ()) - 1);
        }
        for (int y = exit.pos.getY() + 1; y <= top && score < 4; y++) {
            var pos = exit.pos.atY(y);
            int sides = solidSides(pos, Direction.Axis.Y);
            if (sides > score) {
                best = pos;
                score = sides;
            }
        }
        return best;
    }

    private int solidSides(BlockPos pos, Direction.Axis axis) {
        int count = 0;
        for (var side : SIDES) {
            if (side.getAxis() == axis) continue;
            var other = pos.relative(side);
            if (world.isLoaded(other) && !passable(other, world.getBlockState(other))) count++;
        }
        return count;
    }

    private boolean passable(BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof RoomSeal) return false;
        if (state.hasProperty(BlockStateProperties.OPEN)) return state.getValue(BlockStateProperties.OPEN);
        return state.isAir() || state.getBlock() instanceof BedBlock || state.getBlock() instanceof AbstractBlockHut<?>
                || state.getCollisionShape(world, pos).isEmpty();
    }

    // A solid table or stack of blocks obstructs movement without necessarily forming the outer shell.
    // Bridge only uninterrupted solid runs between two cells of this same room, never a second air space.
    private boolean includeFurniture() {
        var furniture = new HashSet<BlockPos>();
        int remaining = limit * 6;
        for (var direction : AXES) {
            var axis = direction.getAxis();
            var ends = new HashMap<BlockPos, Integer>();
            for (var pos : space) {
                ends.merge(pos.relative(direction, -pos.get(axis)), pos.get(axis), Math::max);
            }
            for (var pos : surfaces) {
                if (!space.contains(pos.relative(direction.getOpposite()))) continue;
                int end = ends.get(pos.relative(direction, -pos.get(axis)));
                if (end <= pos.get(axis)) continue;
                var cursor = pos;
                while (!space.contains(cursor)) {
                    if (--remaining < 0) return false;
                    if (!world.isLoaded(cursor)) break;
                    var state = world.getBlockState(cursor);
                    if (state.getBlock() instanceof RoomSeal || state.hasProperty(BlockStateProperties.OPEN) || passable(cursor, state)) break;
                    cursor = cursor.relative(direction);
                }
                if (!space.contains(cursor)) continue;
                for (var p = pos; !p.equals(cursor); p = p.relative(direction)) {
                    furniture.add(p);
                    if (space.size() + furniture.size() > limit) return false;
                }
            }
        }
        for (var pos : surfaces) {
            if (!furniture.contains(pos) && inCorner(pos)) furniture.add(pos);
        }
        if (space.size() + furniture.size() > limit) return false;
        space.addAll(furniture);
        surfaces.removeAll(furniture);
        // Include the floor, wall or roof concealed by furniture, without extending the flood fill.
        for (var pos : furniture) {
            for (var side : SIDES) {
                var next = pos.relative(side);
                if (!space.contains(next) && world.isLoaded(next) && !passable(next, world.getBlockState(next)))
                    surfaces.add(next);
            }
        }
        return true;
    }

    // A single solid furnishing in a corner has three exposed faces and three solid supports.
    private boolean inCorner(BlockPos pos) {
        var state = world.getBlockState(pos);
        if (state.getBlock() instanceof RoomSeal || state.hasProperty(BlockStateProperties.OPEN)) return false;
        for (var side : AXES) {
            var a = pos.relative(side);
            var b = pos.relative(side.getOpposite());
            if (space.contains(a) == space.contains(b)) return false;
            var support = space.contains(a) ? b : a;
            if (!world.isLoaded(support) || passable(support, world.getBlockState(support))) return false;
        }
        return true;
    }

    private RoomReport count(ManagedArea area) {
        var counter = new RoomReport.Counter();
        for (var pos : space) {
            if (!area.contains(pos)) continue;
            var state = world.getBlockState(pos);
            if (!state.isAir() && !(state.getBlock() instanceof AbstractBlockHut<?>))
                counter.add(Part.INTERIOR, state.getBlock());
        }
        for (var pos : surfaces) {
            if (!area.contains(pos)) continue;
            var part = space.contains(pos.above()) ? Part.FLOOR
                    : space.contains(pos.below()) ? Part.ROOF : Part.WALL;
            var block = world.getBlockState(pos).getBlock();
            if (!(block instanceof RoomSeal)) counter.add(part, block);
        }
        return counter.finish();
    }
}
