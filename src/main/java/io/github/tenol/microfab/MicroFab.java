package io.github.tenol.microfab;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(MicroFab.MOD_ID)
public final class MicroFab {
    public static final String MOD_ID = "microfab";

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    public static final DeferredItem<Item> QUARTZ_POWDER = ITEMS.registerSimpleItem("quartz_powder");
    public static final DeferredItem<Item> COAL_POWDER = ITEMS.registerSimpleItem("coal_powder");
    public static final DeferredItem<Item> TECHNICAL_SILICON = ITEMS.registerSimpleItem("technical_silicon");

    public MicroFab(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener(this::addCreativeItems);
    }

    private void addCreativeItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.INGREDIENTS)) {
            event.accept(QUARTZ_POWDER.get());
            event.accept(COAL_POWDER.get());
            event.accept(TECHNICAL_SILICON.get());
        }
    }
}
