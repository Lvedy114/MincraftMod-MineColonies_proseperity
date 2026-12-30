package io.github.lvedy114.minecolonies.prosperity.api.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.AABB;

/** Inclusive block coordinates. Two boxes sharing only an outside face do not overlap. */
public record ManagedArea(BlockPos min, BlockPos max) {
    public ManagedArea {
        min = min.immutable();
        max = max.immutable();
        if (min.getX() > max.getX() || min.getY() > max.getY() || min.getZ() > max.getZ())
            throw new IllegalArgumentException("Empty management area");
    }

    public static ManagedArea between(BlockPos a, BlockPos b) {
        return new ManagedArea(BlockPos.min(a, b), BlockPos.max(a, b));
    }

    public boolean contains(BlockPos p) {
        return min.getX() <= p.getX() && p.getX() <= max.getX()
                && min.getY() <= p.getY() && p.getY() <= max.getY()
                && min.getZ() <= p.getZ() && p.getZ() <= max.getZ();
    }

    public boolean contains(ManagedArea area) { return contains(area.min) && contains(area.max); }

    public boolean intersects(ManagedArea b) {
        return min.getX() <= b.max.getX() && max.getX() >= b.min.getX()
                && min.getY() <= b.max.getY() && max.getY() >= b.min.getY()
                && min.getZ() <= b.max.getZ() && max.getZ() >= b.min.getZ();
    }

    public ManagedArea intersection(ManagedArea b) {
        return new ManagedArea(BlockPos.max(min, b.min), BlockPos.min(max, b.max));
    }

    public int width() { return max.getX() - min.getX() + 1; }
    public int height() { return max.getY() - min.getY() + 1; }
    public int depth() { return max.getZ() - min.getZ() + 1; }
    public long volume() { return (long) width() * height() * depth(); }
    public AABB box() { return AABB.encapsulatingFullBlocks(min, max); }

    private static BlockPos with(BlockPos pos, Direction.Axis axis, int coordinate) {
        return pos.relative(axis, coordinate - pos.get(axis));
    }

    /** Of the separating cuts that keep the core, choose the one retaining the most volume. */
    public ManagedArea excluding(BlockPos core, ManagedArea obstacle) {
        if (!intersects(obstacle)) return this;
        if (!contains(core) || obstacle.contains(core)) throw new IllegalArgumentException("Core is occupied");
        ManagedArea best = null;
        for (var axis : Direction.Axis.values()) {
            ManagedArea cut;
            if (core.get(axis) < obstacle.min.get(axis))
                cut = new ManagedArea(min, with(max, axis, obstacle.min.get(axis) - 1));
            else if (core.get(axis) > obstacle.max.get(axis))
                cut = new ManagedArea(with(min, axis, obstacle.max.get(axis) + 1), max);
            else continue;
            if (best == null || cut.volume() > best.volume()) best = cut;
        }
        return best;
    }

    public void write(FriendlyByteBuf buf) { buf.writeBlockPos(min); buf.writeBlockPos(max); }
    public static ManagedArea read(FriendlyByteBuf buf) { return between(buf.readBlockPos(), buf.readBlockPos()); }
}
