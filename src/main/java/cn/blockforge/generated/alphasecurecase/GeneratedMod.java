package cn.blockforge.generated.alphasecurecase;

import net.fabricmc.api.ModInitializer;

public final class GeneratedMod implements ModInitializer {
    public static final String MOD_ID = "alpha_secure_case";

    @Override
    public void onInitialize() {
        ModRegistry.init();
        RitualRegistry.init();
        DspRadioItem.init();
        UnFieldPhoneItem.init();
        PouchRegistry.init();
        BackpackRegistry.init();
        ChestRigRegistry.init();
        UnHelmetItem.init();
        UnMissionBadgeItem.init();
        ScavengerRegistry.init();
        UnSoldierRegistry.init();
        SpawnSwitchItem.init();
        SpawnSwitch.init();
        UnVillageGarrison.init();
        AddonGuideRegistry.init();
        RitualLoot.init();
        SecureCaseScreenMenu.init();
        ModCreativeTabs.init();
        PlayerSecureCaseData.init();
        PlayerBadgeData.init();
        ModEvents.init();
        RitualEvents.init();
        ModNetworking.init();
    }
}
