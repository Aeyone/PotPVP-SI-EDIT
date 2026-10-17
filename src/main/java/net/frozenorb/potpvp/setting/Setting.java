package net.frozenorb.potpvp.setting;

import com.google.common.collect.ImmutableList;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Getter;

import static org.bukkit.ChatColor.*;

@AllArgsConstructor
public enum Setting {

    SHOW_SCOREBOARD(
            AQUA + "Match Scoreboard",
            ImmutableList.of(),
            Material.ITEM_FRAME,
            GREEN + "Enable",
            RED + "Disable",
            true,
            (String) null
    ),
    SHOW_SPECTATOR_JOIN_MESSAGES(
            AQUA + "Spectator Join Messages",
            ImmutableList.of(),
            Material.BONE,
            GREEN + "Enable",
            RED + "Disable",
            true,
            (String) null
    ),
    VIEW_OTHER_SPECTATORS(
            AQUA + "Other Spectators",
            ImmutableList.of(),
            Material.GLASS_BOTTLE,
            GREEN + "Enable",
            RED + "Disable",
            true,
            (String) null
    ),
    ALLOW_SPECTATORS(
            AQUA + "Allow Spectators",
            ImmutableList.of(),
            Material.REDSTONE_TORCH_ON,
            GREEN + "Enable",
            RED + "Disable",
            true,
            (String) null
    ),
    RECEIVE_DUELS(
            AQUA + "Duel Invites",
            ImmutableList.of(),
            Material.FIRE,
            GREEN + "Enable",
            RED + "Disable",
            true,
            "potpvp.toggleduels"
    ),
    VIEW_OTHERS_LIGHTNING(
            AQUA + "Death Lightning",
            ImmutableList.of(),
            Material.TORCH,
            GREEN + "Enable",
            RED + "Disable",
            true,
            (String) null
    ),
    NIGHT_MODE(
            AQUA + "Night Mode",
            ImmutableList.of(),
            Material.GLOWSTONE,
            GREEN + "Enable",
            RED + "Disable",
            false,
            (String) null
    ),
    ENABLE_GLOBAL_CHAT(
            AQUA + "Global Chat",
            ImmutableList.of(),
            Material.BOOK_AND_QUILL,
            GREEN + "Enable",
            RED + "Disable",
            true,
            (String) null
    ),
    SEE_TOURNAMENT_JOIN_MESSAGE(
            AQUA + "Tournament Join Messages",
            ImmutableList.of(),
            Material.IRON_DOOR,
            GREEN + "Enable",
            RED + "Disable",
            true,
            (String) null
    ),
    SEE_TOURNAMENT_ELIMINATION_MESSAGES(
            AQUA + "Tournament Elimination Messages",
            ImmutableList.of(),
            Material.SKULL_ITEM,
            GREEN + "Enable",
            RED + "Disable",
            true,
            (String) null
    ),
    SELECT_MAP(
            AQUA + "Select Arena",
            ImmutableList.of(),
            Material.EMPTY_MAP,
            GREEN + "Enable",
            RED + "Disable",
            true,
            (String) null
    ),
    SHOW_POTION_ACC(
            AQUA + "Show Potion Accuracy On The Tab List",
            ImmutableList.of(),
            Material.POTION,
            GREEN + "Enable",
            RED + "Disable",
            true,
            (String) null
    ),
    FAMOUS_JOIN_QUEUE(
            AQUA + "Random Bot Queue",
            ImmutableList.of(),
            Material.GOLD_SWORD,
            GREEN + "Enable",
            RED + "Disable",
            true,
            (String) null
    );

    /**
     * Friendly (colored) display name for this setting
     */
    @Getter private final String name;

    /**
     * Friendly (colored) description for this setting
     */
    @Getter private final List<String> description;

    /**
     * Material to be used when rendering an icon for this setting
     * @see net.frozenorb.potpvp.setting.menu.SettingButton
     */
    @Getter private final Material icon;

    /**
     * Text to be shown when rendering an icon for this setting, while enabled
     * @see net.frozenorb.potpvp.setting.menu.SettingButton
     */
    @Getter private final String enabledText;

    /**
     * Text to be shown when rendering an icon for this setting, while enabled
     * @see net.frozenorb.potpvp.setting.menu.SettingButton
     */
    @Getter private final String disabledText;

    /**
     * Default value for this setting, will be used for players who haven't
     * updated the setting and if a player's settings fail to load.
     */
    private final boolean defaultValue;

    /**
     * The permission required to be able to see and update this setting,
     * null means no permission is required to update/see.
     */
    private final String permission;

    // Using @Getter means the method would be 'isDefaultValue',
    // which doesn't correctly represent this variable.
    public boolean getDefaultValue() {
        return defaultValue;
    }

    public boolean canUpdate(Player player) {
        return permission == null || player.hasPermission(permission);
    }

}