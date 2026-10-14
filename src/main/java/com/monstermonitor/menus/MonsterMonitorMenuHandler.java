package com.monstermonitor.menus;

import com.monstermonitor.MonsterMonitorConfig;
import com.monstermonitor.MonsterMonitorPlugin;
import com.monstermonitor.data.MonsterMonitorLogger;
import com.monstermonitor.data.NpcData;

import net.runelite.api.Client;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.NPC;
import net.runelite.api.events.MenuOpened;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.util.Text;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Handles adding custom menu entries for Monster Monitor.
 * Manages the creation of "Monitor" and "Ignore" options.
 */
@Singleton
public class MonsterMonitorMenuHandler {
    private static final String MONITOR_OPTION = "Monitor";
    private static final String IGNORE_OPTION = "Ignore";
    @Inject
    private MonsterMonitorPlugin plugin;
    @Inject
    private MonsterMonitorLogger logger;
    @Inject
    private Client client;
    @Inject
    private MonsterMonitorConfig config;

    @Subscribe
    public void onMenuOpened(MenuOpened event) {
        if (!config.showRightClickMenuEntries()) {
            return;
        }

        for (MenuEntry menuEntry : event.getMenuEntries()) {
            NPC npc = menuEntry.getNpc();
            if (npc != null && npc.getCombatLevel() > 0 && "Attack".equals(Text.removeTags(menuEntry.getOption()))) {
                addCustomMenuOptions(npc);
                return;
            }
        }
    }

    private void addCustomMenuOptions(NPC npc) {
        if (npc.getName() == null) {
            return;
        }
        String npcName = Text.removeTags(npc.getName()).trim();
        String target = npcName + " (level-" + npc.getCombatLevel() + ")";
        NpcData npcData = logger.getNpcData(npcName);

        if (npcData == null || npcData.isIgnored() || !npcData.isLimitSet()) {
            addMenuOption(MONITOR_OPTION, target, () -> plugin.setNpcToMonitor(npcName, 10));
        }
        if (npcData == null || !npcData.isIgnored()) {
            addMenuOption(IGNORE_OPTION, target, () -> plugin.setNpcToIgnore(npcName));
        }
    }

    private void addMenuOption(String option, String target, Runnable action) {
        int session = plugin.getSessionId();
        client.getMenu()
                .createMenuEntry(1)
                .setOption(option)
                .setTarget(target)
                .setType(MenuAction.RUNELITE)
                .onClick(e -> {
                    if (session == plugin.getSessionId()) {
                        action.run();
                    }
                });
    }
}
