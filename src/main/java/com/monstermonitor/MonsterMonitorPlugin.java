package com.monstermonitor;

import com.monstermonitor.data.MonsterMonitorLogger;
import com.monstermonitor.data.NpcData;
import com.monstermonitor.menus.MonsterMonitorMenuHandler;
import com.monstermonitor.tracking.DeathTracker;
import com.monstermonitor.ui.MonsterMonitorOverlay;
import com.monstermonitor.ui.MonsterMonitorPanel;
import com.monstermonitor.ui.MonsterMonitorPopup;

import com.google.inject.Provides;
import lombok.Getter;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.eventbus.EventBus;

import javax.inject.Inject;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;

@PluginDescriptor(
        name = "Monster Monitor",
        internalName = "monster-monitor",
        legacyDataDirectory = "monstermonitor",
        description = "Tracks NPC kills and allows setting kill limits",
        tags = {"npc", "kill", "limit", "mm"}
)
public class MonsterMonitorPlugin extends Plugin
{
    @Inject
    MonsterMonitorConfig config;

    @Inject
    private EventBus eventBus;

    @Inject
    MonsterMonitorLogger logger;

    @Inject
    MonsterMonitorOverlay overlay;

    @Inject
    MonsterMonitorPanel panel;

    @Inject
    OverlayManager overlayManager;

    @Inject
    ClientToolbar clientToolbar;

    @Inject
    Client client;

    @Inject
    ClientThread clientThread;

    @Inject
    DeathTracker deathTracker;

    @Inject
    MonsterMonitorMenuHandler menuHandler;

    @Inject
    private MonsterMonitorPopup popup;

    @Inject
    private ConfigManager configManager;

    private NavigationButton navButton;
    private volatile boolean initialized;
    private volatile boolean running;
    private String playerName;
    @Getter
    private volatile int sessionId;
    private boolean overlayVisible;
    private final AtomicBoolean uiUpdatePending = new AtomicBoolean();

    @Provides
    MonsterMonitorConfig provideConfig(ConfigManager configManager)
    {
        return configManager.getConfig(MonsterMonitorConfig.class);
    }

    public void resetProgressBarColors() {
        configManager.unsetConfiguration("monster monitor", "progressBarStartColor");
        configManager.unsetConfiguration("monster monitor", "progressBarMidColor");
        configManager.unsetConfiguration("monster monitor", "progressBarEndColor");
        configManager.unsetConfiguration("monster monitor", "resetProgressBarColors");
        updateUI();
    }

    /**
     * Initializes the plugin, setting up UI components and registering events.
     */
    @Override
    protected void startUp() throws Exception
    {
        running = true;
        eventBus.register(deathTracker);
        eventBus.register(menuHandler);
        eventBus.register(popup);

        // Load the plugin icon and create a navigation button.
        final BufferedImage icon = ImageUtil.loadImageResource(getClass(), "/net/runelite/client/plugins/MonsterMonitor/icon.png");
        navButton = NavigationButton.builder()
                .tooltip("Monster Monitor")
                .icon(icon)
                .panel(panel)
                .build();
        clientToolbar.addNavigation(navButton);
        clientThread.invoke(() -> {
            if (running) {
                deathTracker.reset();
                popup.startUpPopup();
                initializePlayer();
            }
        });
    }

    /**
     * Handles plugin shutdown, including saving logs and removing UI elements.
     */
    @Override
    protected void shutDown() throws Exception
    {
        running = false;
        initialized = false;
        sessionId++;
        playerName = null;
        eventBus.unregister(deathTracker);
        eventBus.unregister(menuHandler);
        eventBus.unregister(popup);
        overlayManager.remove(overlay);
        overlayVisible = false;
        overlay.updateOverlayData(Collections.emptyList());
        clientToolbar.removeNavigation(navButton);
        clientThread.invoke(() -> {
            deathTracker.reset();
            popup.shutdownPopup();
        });
        logger.close();
    }

    @Subscribe
    public void onGameStateChanged(GameStateChanged event)
    {
        if (event.getGameState() == GameState.LOGIN_SCREEN) {
            initialized = false;
            sessionId++;
            playerName = null;
            deathTracker.reset();
            popup.shutdownPopup();
            logger.close();
            SwingUtilities.invokeLater(panel::resetSession);
            updateUI();
        } else if (event.getGameState() == GameState.HOPPING) {
            deathTracker.reset();
            popup.shutdownPopup();
        } else if (event.getGameState() == GameState.LOGGED_IN) {
            popup.startUpPopup();
            initializePlayer();
        }
    }

    @Subscribe(priority = 1)
    public void onGameTick(GameTick event)
    {
        initializePlayer();
    }

    private void initializePlayer() {
        Player localPlayer = client.getLocalPlayer();
        if (!running || localPlayer == null || localPlayer.getName() == null) {
            return;
        }
        String name = localPlayer.getName();
        if (initialized && name.equals(playerName)) {
            return;
        }

        initialized = false;
        sessionId++;
        deathTracker.reset();
        popup.shutdownPopup();
        int expectedSession = sessionId;
        logger.initialize(this::getPluginDirectory, name).thenRun(() -> {
            if (running && expectedSession == sessionId) {
                updateUI();
            }
        });
        playerName = name;
        initialized = true;
        popup.startUpPopup();
        SwingUtilities.invokeLater(panel::resetSession);
        updateUI();
    }

    /**
     * Logs a death for a specific NPC and updates the UI accordingly.
     */
    public void logDeath(String npcName)
    {
        if (running && initialized)
        {
            int expectedSession = sessionId;
            logger.logDeath(npcName).thenAccept(npcData -> clientThread.invoke(() -> {
                if (npcData != null && running && initialized && expectedSession == sessionId) {
                    updateUI();
                    checkKillLimit(npcData);
                }
            }));
        }
    }

    /**
     * Updates the UI elements, including the overlay and panel.
     */
    public void updateUI()
    {
        if (running && uiUpdatePending.compareAndSet(false, true))
        {
            SwingUtilities.invokeLater(() -> {
                uiUpdatePending.set(false);
                if (running) {
                    updateOverlay();
                    panel.updatePanel();
                }
            });
        }
    }

    /**
     * Checks whether this kill reached a limit and sends one notification.
     */
    private void checkKillLimit(NpcData npcData)
    {
        if (!npcData.isLimitSet() || npcData.getKillLimit() <= 0
                || npcData.getKillCountForLimit() != npcData.getKillLimit()
                || !npcData.isNotifyOnLimit() || !config.notifyOnLimit())
        {
            return;
        }

        if (config.enableSoundAlerts()) {
            Toolkit.getDefaultToolkit().beep();
        }
        if (config.showChatNotifications()) {
            String message = "<col=ff0000>" + config.customNotificationMessage().replace("{npc}", npcData.getNpcName()) + "</col>";
            client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", message, null);
        }
        if (config.showPopup()) {
            popup.showPopup(npcData.getNpcName());
        }
    }

    /**
     * Retrieves the list of tracked NPCs.
     */
    public List<NpcData> getTrackedNpcs()
    {
        return logger.getNpcs();
    }

    public void updateOverlay() {
        boolean hasGoals = overlay.updateOverlayData(getTrackedNpcs());
        boolean visible = running && initialized && config.showOverlay() && hasGoals;
        if (visible != overlayVisible) {
            if (visible) {
                overlayManager.add(overlay);
            } else {
                overlayManager.remove(overlay);
            }
            overlayVisible = visible;
        }
    }

    public void updateNpcData(String npcName, Consumer<NpcData> update) {
        mutateLog(() -> logger.updateNpcData(npcName, update));
    }

    public void removeNpcFromLog(String npcName) {
        mutateLog(() -> logger.removeNpcFromLog(npcName));
    }

    private void mutateLog(Supplier<CompletableFuture<Void>> change) {
        int expectedSession = sessionId;
        clientThread.invoke(() -> {
            if (running && initialized && expectedSession == sessionId) {
                change.get().thenRun(() -> {
                    if (running && expectedSession == sessionId) {
                        updateUI();
                    }
                });
            }
        });
    }

    /**
     * Sets the specified NPC to be monitored with a given kill limit.
     */
    public void setNpcToMonitor(String npcName, int killLimit) {
        if (killLimit < 0) {
            return;
        }
        updateNpcData(npcName, npcData -> {
            if (!npcData.isLimitSet() || npcData.getKillLimit() != killLimit) {
                npcData.resetKillCountForLimit();
            }
            npcData.setKillLimit(killLimit);
            npcData.setLimitSet(true);
            npcData.setIgnored(false);
        });
    }

    /**
     * Sets the specified NPC to be ignored, preventing it from being tracked.
     */
    public void setNpcToIgnore(String npcName) {
        updateNpcData(npcName, npcData -> {
            npcData.setIgnored(true);
            npcData.setLimitSet(false);
            npcData.setKillLimit(0);
            npcData.resetKillCountForLimit();
        });
    }

    @Subscribe
    public void onConfigChanged(ConfigChanged event)
    {
        if (!"monster monitor".equals(event.getGroup())) {
            return;
        }
        if ("resetProgressBarColors".equals(event.getKey()) && Boolean.parseBoolean(event.getNewValue())) {
            resetProgressBarColors();
        } else {
            updateUI();
        }
    }
}
