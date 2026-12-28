package com.goodcontent.wildfruittrees;

import com.ferreusveritas.dynamictrees.block.branch.BranchBlock;
import com.ferreusveritas.dynamictrees.block.rooty.RootyBlock;
import com.ferreusveritas.dynamictrees.tree.family.Family;
import com.ferreusveritas.dynamictrees.tree.species.Species;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import java.util.ArrayDeque;
import java.util.HashSet;

/** Bounded, loaded-only root lookup. Never substitutes the family's common species. */
public final class LoadedTreeLookup {
    private static final int MAX_VISITED = 4096;
    private static final int MAX_DISTANCE = 128;
    private LoadedTreeLookup() {}

    public static boolean isProtected(BlockGetter getter, BlockPos start) {
        if (!(getter instanceof Level level) || !level.hasChunkAt(start)) return false;
        BlockState state = level.getBlockState(start);
        // Thick trunks expose shell blocks around their center. Follow only loaded local
        // shell directions; never invoke a native helper that could request another chunk.
        for (int step = 0; step < 3 && state.getBlock() instanceof com.ferreusveritas.dynamictrees.block.branch.TrunkShellBlock shell; step++) {
            var direction = shell.getMuseDir(state, start);
            if (direction == null) return false;
            start = start.offset(direction.getOffset());
            if (!level.hasChunkAt(start)) return false;
            state = level.getBlockState(start);
        }
        if (state.getBlock() instanceof RootyBlock rooty)
            return protectedRoot(level, start, rooty, state);
        if (!(state.getBlock() instanceof BranchBlock branch)) return false;
        Family family = branch.getFamily();
        ArrayDeque<BlockPos> pending = new ArrayDeque<>();
        HashSet<BlockPos> seen = new HashSet<>();
        pending.add(start.immutable());
        seen.add(start);
        while (!pending.isEmpty()) {
            BlockPos pos = pending.removeFirst();
            BlockState current = level.getBlockState(pos);
            if (!(current.getBlock() instanceof BranchBlock currentBranch) || currentBranch.getFamily() != family) continue;
            int radius = currentBranch.getRadius(current);
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (!level.hasChunkAt(next)) continue;
                BlockState neighbor = level.getBlockState(next);
                if (neighbor.getBlock() instanceof RootyBlock rooty
                        && next.relative(rooty.getTrunkDirection(level, next)).equals(pos)) {
                    Species species = rooty.getSpecies(neighbor, level, next);
                    // DT does not assign an owner to an individual segment where two same-family
                    // networks genuinely connect. Protect that shared network if either root needs
                    // protection; an ordinary root is not evidence that the other root is absent.
                    if (species.getFamily() == family && protectedIdentity(level, next, species)) return true;
                }
                if (seen.size() < MAX_VISITED && start.distManhattan(next) <= MAX_DISTANCE && !seen.contains(next)
                        && neighbor.getBlock() instanceof BranchBlock adjacent && adjacent.getFamily() == family
                        && adjacent.getRadiusForConnection(neighbor,level,next,currentBranch,direction,radius) > 0
                        && currentBranch.getRadiusForConnection(current,level,pos,adjacent,direction.getOpposite(),adjacent.getRadius(neighbor)) > 0) {
                    seen.add(next);
                    pending.addLast(next);
                }
            }
        }
        return false;
    }
    private static boolean protectedRoot(Level level, BlockPos pos, RootyBlock rooty, BlockState state) {
        return protectedIdentity(level, pos, rooty.getSpecies(state, level, pos));
    }
    private static boolean protectedIdentity(Level level, BlockPos root, Species species) {
        String id = species.getRegistryName().toString();
        return WildFruitPolicy.fixedTree(id)
            // Do not claim provenance on an unreadable ledger, but retain protection until it is repaired.
            || WildFruitPolicy.MEGA_CACTUS.equals(id) && level instanceof net.minecraft.server.level.ServerLevel server
                && !com.goodcontent.wildfruittrees.compat.RootLedger.get(server).supported()
            || com.goodcontent.wildfruittrees.compat.RootLedger.inherited(level, root, id);
    }
}
