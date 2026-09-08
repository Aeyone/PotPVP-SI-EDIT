package net.frozenorb.potpvp.replay.menu.speed;

import java.util.HashMap;
import java.util.Map;
import net.frozenorb.potpvp.replay.playback.ReplaySession;
import net.frozenorb.qlib.menu.Button;
import net.frozenorb.qlib.menu.Menu;
import org.bukkit.entity.Player;

public final class ReplaySpeedMenu extends Menu {

    private final ReplaySession session;

    public ReplaySpeedMenu(ReplaySession session) {
        this.session = session;
        setPlaceholder(true);
    }

    @Override
    public String getTitle(Player player) {
        return "Speed Setting";
    }

    @Override
    public int size(Map<Integer, Button> buttons) {
        return 27;
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        session.requireOpen();
        Map<Integer, Button> buttons = new HashMap<>();
        buttons.put(11, new ReplaySpeedButton(session, 0.5));
        buttons.put(13, new ReplaySpeedButton(session, 1));
        buttons.put(15, new ReplaySpeedButton(session, 2));
        return buttons;
    }
}
