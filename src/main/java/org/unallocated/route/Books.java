package org.unallocated.route;

import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.decoration.ItemFrame;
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
    public static ItemStack diary() { return book("Noor", "Noor", "book.unallocated.diary.", 5); }
    public static ItemStack kai() { return book("Kai", "Kai", "book.unallocated.kai.", 3); }
    public static ItemStack home() { return book("Casa", "Noor", "book.unallocated.home.", 1); }
    /** What the program has written under the recording of Kai. */
    static ItemStack recording() { return book("Kai.dat", "?", "book.unallocated.recording.", 1); }
    /** Named on an anvil by her, and they do not wear out. */
    static ItemStack shears() {
        ItemStack stack = new ItemStack(Items.SHEARS); stack.set(DataComponents.CUSTOM_NAME, Component.translatable("item.unallocated.shears")); stack.set(DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE); return stack;
    }
    /** Zuri's way out; what Kai knows about it; and the last Noor wrote. */
    static ItemStack trick() { return book("Zuri II", "Zuri", "book.unallocated.trick.", 7); }
    static ItemStack room() { return book("Kai II", "Kai", "book.unallocated.room.", 8); }
    static ItemStack last() { return book("Noor II", "Noor", "book.unallocated.last.", 8); }
    /** What is left in each place where they lived. */
    public static ItemStack score() { return book("Marcador", "Zuri", "book.unallocated.score.", 3); }
    public static ItemStack farm() { return book("Zuri I", "Zuri", "book.unallocated.zuri.", 3); }
    public static ItemStack watch() { return book("Torre", "Kai", "book.unallocated.watch.", 2); }
    /** Marks what lies on a table to be picked up; the second tag says which of the things in {@link #onTable} it is. */
    public static final String TABLE_TAG = "unallocated.table", TABLE_ID = "unallocated.table.";
    /** Lays something on a table, to be picked up with a click. {@code where} is the air right above the table. */
    public static void lay(ServerLevel level, BlockPos where, ItemStack thing, String id) {
        var frame = new ItemFrame(level, where, Direction.UP);
        frame.setItem(thing, false); frame.setInvisible(true); frame.setPermanentlyInvulnerable(true); frame.addTag(TABLE_TAG); frame.addTag(TABLE_ID + id);
        if (!level.addFreshEntity(frame)) throw new IllegalStateException("Nothing could be laid on the table at " + where);
    }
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
