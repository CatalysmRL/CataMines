package me.catalysmrl.catamines.mine.components.region;

import com.sk89q.worldedit.IncompleteRegionException;
import com.sk89q.worldedit.regions.RegionSelector;
import me.catalysmrl.catamines.api.serialization.SectionSerializable;
import me.catalysmrl.catamines.api.mine.CataMine;
import me.catalysmrl.catamines.api.mine.PropertyHolder;
import me.catalysmrl.catamines.api.mine.Targetable;
import me.catalysmrl.catamines.mine.components.composition.CataMineComposition;
import me.catalysmrl.catamines.mine.components.manager.choice.Choice;
import me.catalysmrl.catamines.mine.components.manager.choice.ChoiceManager;
import me.catalysmrl.catamines.mine.components.manager.choice.Identifiable;
import me.catalysmrl.catamines.api.rewards.RewardHolder;

public interface CataMineRegion
        extends Identifiable, Choice, SectionSerializable, PropertyHolder, Targetable, RewardHolder {

    void setMine(CataMine mine);

    boolean contains(org.bukkit.Location location);

    String getName();

    void setName(String name);

    void fill();

    /**
     * @throws IncompleteRegionException if the selection isn't complete. Checked in WorldEdit, unchecked
     *                                   in FAWE, so always declare and handle it.
     */
    void redefineRegion(RegionSelector selector) throws IncompleteRegionException;

    RegionType getType();

    ChoiceManager<CataMineComposition> getCompositionManager();

    long getVolume();

    CataMineRegion clone();

    enum RegionType {
        SELECTION,
        SCHEMATIC
    }
}
