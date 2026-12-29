package org.unallocated.route;

import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;

/** Everything written on paper. Pages are language keys, so each player reads them in their own language. */
public final class Books {
    private Books() {}
    public static ItemStack diary() { return book("Noor", "Noor", "book.unallocated.diary.", 3); }
    public static ItemStack kai() { return book("Kai", "Kai", "book.unallocated.kai.", 3); }
    public static ItemStack home() { return book("Casa", "Noor", "book.unallocated.home.", 1); }
    public static ItemStack zuri() { return book("Zuri", "Zuri", "book.unallocated.zuri.", 2); }
    static ItemStack book(String title, String author, String key, int pages) {
        ItemStack stack = new ItemStack(Items.WRITTEN_BOOK);
        List<Filterable<Component>> text = IntStream.range(0, pages).<Filterable<Component>>mapToObj(i -> Filterable.passThrough(Component.translatable(key + i))).toList();
        stack.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(title), author, 0, text, true));
        stack.set(DataComponents.CUSTOM_NAME, Component.translatable(key + "title").withStyle(style -> style.withItalic(false)));
        return stack;
    }
    /** Gives a note once: a player who already carries it is not given another. */
    static boolean give(ServerPlayer player, ItemStack note) {
        String title = note.get(DataComponents.WRITTEN_BOOK_CONTENT).title().raw();
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var held = player.getInventory().getItem(i).get(DataComponents.WRITTEN_BOOK_CONTENT);
            if (held != null && held.title().raw().equals(title)) return false;
        }
        return player.getInventory().add(note);
    }
}
