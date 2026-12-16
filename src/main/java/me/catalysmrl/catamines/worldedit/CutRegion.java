package me.catalysmrl.catamines.worldedit;

import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.AbstractRegion;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.regions.RegionOperationException;

/**
 * A region cut off below {@code minY} and above {@code maxY}: a sphere on the ground becomes a dome. Its bounding box
 * stops at the cut, so everything that goes by the box (filling, the WorldGuard region, standing on top after a
 * reset) follows it.
 * <p>
 * Fills must use it as a mask ({@code RegionMask}) over its bounding box, never {@code setBlocks(region, ...)}
 * directly: FastAsyncWorldEdit fills its own region types in its own ways and doesn't know this one.
 */
public final class CutRegion extends AbstractRegion {

    private final Region inner;
    private final int minY;
    private final int maxY;
    private long volume = -1;

    public CutRegion(Region inner, int minY, int maxY) {
        super(inner.getWorld());
        this.inner = inner;
        this.minY = Math.max(minY, inner.getMinimumPoint().y());
        this.maxY = Math.min(maxY, inner.getMaximumPoint().y());
    }

    /** The region before the cut. */
    public Region inner() {
        return inner;
    }

    @Override
    public BlockVector3 getMinimumPoint() {
        return inner.getMinimumPoint().withY(minY);
    }

    @Override
    public BlockVector3 getMaximumPoint() {
        return inner.getMaximumPoint().withY(maxY);
    }

    @Override
    public boolean contains(BlockVector3 position) {
        return position.y() >= minY && position.y() <= maxY && inner.contains(position);
    }

    @Override
    public long getVolume() {
        if (volume < 0) {
            long count = 0;
            for (BlockVector3 ignored : this)
                count++;
            volume = count;
        }
        return volume;
    }

    @Override
    public void expand(BlockVector3... changes) throws RegionOperationException {
        throw new RegionOperationException("A cut region can't be expanded");
    }

    @Override
    public void contract(BlockVector3... changes) throws RegionOperationException {
        throw new RegionOperationException("A cut region can't be contracted");
    }

    @Override
    public void shift(BlockVector3 change) throws RegionOperationException {
        throw new RegionOperationException("A cut region can't be moved");
    }
}
