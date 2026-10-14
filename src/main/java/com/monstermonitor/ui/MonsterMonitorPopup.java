package com.monstermonitor.ui;

import com.monstermonitor.MonsterMonitorConfig;

import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.WidgetNode;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetModalMode;
import net.runelite.client.eventbus.Subscribe;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.util.ArrayDeque;
import java.util.Queue;

/**
 * Handles displaying a modal popup when a player reaches the kill limit for an NPC.
 */
@Singleton
@Slf4j
public class MonsterMonitorPopup {
    private static final int SCRIPT_ID = 3343;
    private WidgetNode popupWidgetNode;
    private int popupParent;
    private final Queue<String> queuedPopups = new ArrayDeque<>();
    @Inject
    private Client client;
    @Inject
    private MonsterMonitorConfig config;
    private boolean active;

    public void startUpPopup() {
        active = true;
    }

    public void showPopup(String npcName) {
        if (active && config.showPopup()) {
            queuedPopups.add(npcName);
        }
    }

    @Subscribe
    public void onGameTick(GameTick event) {
        if (!active || client.getGameState() != GameState.LOGGED_IN) {
            return;
        }
        if (!config.showPopup()) {
            shutdownPopup();
            active = true;
            return;
        }

        if (popupWidgetNode != null) {
            if (client.getComponentTable().get(popupParent) != popupWidgetNode) {
                popupWidgetNode = null;
            } else {
                Widget widget = client.getWidget(InterfaceID.NotificationDisplay.CONTAINER);
                if (widget != null && widget.getWidth() > 0) {
                    return;
                }
                closePopup();
            }
        }

        if (queuedPopups.isEmpty()) {
            return;
        }
        int componentId = getParentComponentId();
        if (client.getWidget(componentId) == null || client.getComponentTable().get(componentId) != null) {
            return;
        }

        try {
            popupWidgetNode = client.openInterface(componentId, InterfaceID.NOTIFICATION_DISPLAY, WidgetModalMode.MODAL_CLICKTHROUGH);
            if (popupWidgetNode != null) {
                popupParent = componentId;
                String npcName = queuedPopups.remove();
                client.runScript(SCRIPT_ID, "Monster Monitor", "You have reached the kill limit for " + npcName, -1);
            }
        } catch (RuntimeException e) {
            log.warn("Failed to display Monster Monitor popup", e);
            closePopup();
        }
    }

    /**
     * Determines the correct parent component ID based on the UI layout.
     */
    private int getParentComponentId() {
        if (client.isResized()) {
            return client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT) == 1
                    ? InterfaceID.ToplevelPreEoc.NOTIFICATIONS
                    : InterfaceID.ToplevelOsrsStretch.NOTIFICATIONS;
        }
        return InterfaceID.Toplevel.NOTIFICATIONS;
    }

    private void closePopup() {
        if (popupWidgetNode != null) {
            try {
                if (client.getComponentTable().get(popupParent) == popupWidgetNode) {
                    client.closeInterface(popupWidgetNode, true);
                }
            } catch (RuntimeException e) {
                log.warn("Failed to close Monster Monitor popup", e);
            }
            popupWidgetNode = null;
        }
    }

    /**
     * Properly clears all popups and resets the queue on shutdown.
     */
    public void shutdownPopup() {
        active = false;
        queuedPopups.clear();
        closePopup();
    }
}
