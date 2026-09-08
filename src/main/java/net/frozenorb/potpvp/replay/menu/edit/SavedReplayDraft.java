package net.frozenorb.potpvp.replay.menu.edit;

import java.util.UUID;
import java.util.function.Consumer;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

@Getter
public final class SavedReplayDraft {

    private final UUID owner;
    private final String id;
    private final boolean editing;
    private final Consumer<Player> back;
    @Setter private String name;
    private ItemStack icon;

    public SavedReplayDraft(UUID owner, String id, String name, ItemStack icon, boolean editing, Consumer<Player> back) {
        this.owner = owner;
        this.id = id;
        this.name = name;
        this.icon = icon.clone();
        this.editing = editing;
        this.back = back;
    }

    public void setIcon(ItemStack icon) {
        this.icon = icon.clone();
    }
}
