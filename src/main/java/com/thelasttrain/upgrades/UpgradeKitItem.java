package com.thelasttrain.upgrades;

import com.thelasttrain.mechanical.HeavyItem;
import com.thelasttrain.mechanical.sim.Upgrades;

/** A crate with everything one upgrade needs. Carried to its mount and welded on. */
public final class UpgradeKitItem extends HeavyItem {
    private final String mount;

    public UpgradeKitItem(Properties properties, String mount) {
        super(properties, "upgrade_kit_" + Upgrades.name(mount), "upgrade_kit", "upgrade.lasttrain." + Upgrades.name(mount) + ".hint");
        this.mount = mount;
    }

    /** The mount it fits, for example "0/mount_engine". */
    public String mount() {
        return mount;
    }
}
