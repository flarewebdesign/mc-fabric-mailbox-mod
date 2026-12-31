import org.cloudburstmc.nbt.NbtMap;
import org.geysermc.geyser.session.dialog.Dialog;

import java.util.Optional;

// Probe the installed translator using the two body types in MailScreen.
class CheckDialog {
    public static void main(String[] args) throws ReflectiveOperationException {
        // Geyser 2.13.0 b1358 has no public API for individual body entries.
        var read = Dialog.class.getDeclaredMethod("readBody", NbtMap.class);
        read.setAccessible(true);
        var text =
                NbtMap.builder()
                        .putString("type", "minecraft:plain_message")
                        .putString("contents", "Sample letter")
                        .build();
        var stack = NbtMap.builder().putString("id", "minecraft:paper").putInt("count", 1).build();
        var entry =
                NbtMap.builder()
                        .putString("type", "minecraft:item")
                        .putCompound("item", stack)
                        .putCompound("description", text)
                        .build();
        for (var nbt : new NbtMap[] {entry, text}) {
            var result = (Optional<?>) read.invoke(null, nbt);
            System.out.println(nbt.getString("type") + " translated = " + result.isPresent());
        }
    }
}
