package org.unallocated.route;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** What a player still carries from the last time they played here. No kit, no shop: it is a server among friends. */
final class Welcome {
    private Welcome() {}
    static void first(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(Items.SPYGLASS)) return;
        ItemStack glass = new ItemStack(Items.SPYGLASS); glass.set(DataComponents.ITEM_NAME, Component.translatable("item.unallocated.spyglass"));
        p.getInventory().add(glass); p.getInventory().add(new ItemStack(Items.BREAD, 12));
    }
}
