package com.monstermonitor;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import java.awt.Color;

/**
 * The MonsterMonitorConfig interface defines the configuration options for Monster Monitor.
 * It allows users to customize settings such as progress bar colors, overlay visibility,
 * and kill limit notifications.
 */
@ConfigGroup("monster monitor")
public interface MonsterMonitorConfig extends Config {

    @ConfigSection(
            name = "Display & Menus",
            description = "Configure the overlay and NPC right-click options.",
            position = 0
    )
    String displaySection = "displaySection";

    /**
     * Configures whether the Monster Monitor overlay should be displayed.
     *
     * @return true if the overlay should be shown, false otherwise
     */
    @ConfigItem(
            keyName = "showOverlay",
            name = "Show Overlay",
            description = "Toggle to display or hide the Monster Monitor overlay",
            position = 0,
            section = displaySection
    )
    default boolean showOverlay() {
        return true; // Default to showing the overlay
    }

    @ConfigItem(
            keyName = "showTitle",
            name = "Show Overlay Title",
            description = "Toggle the display of the overlay title",
            position = 1,
            section = displaySection
    )
    default boolean showTitle() {
        return true;
    }

    /**
     * Configures whether right-click menu entries should be displayed.
     *
     * @return true if the right-click menu entries should be shown, false otherwise
     */
    @ConfigItem(
            keyName = "showRightClickMenuEntries",
            name = "Show Right-Click Menu Entries",
            description = "Toggle to show or hide the right-click menu entries for NPCs.",
            position = 2,
            section = displaySection
    )
    default boolean showRightClickMenuEntries() {
        return true; // Default to showing right-click menu entries
    }

    @ConfigSection(
            name = "Progress Bar Colors",
            description = "Configure the progress bar gradient.",
            position = 1
    )
    String progressBarColorsSection = "progressBarColorsSection";

    /**
     * Configures the colors for the progress bar.
     *
     * @return the start color of the progress bar.
     */
    @ConfigItem(
            keyName = "progressBarStartColor",
            name = "Start Color",
            description = "Select the color for the start of the progress bar.",
            position = 0,
            section = progressBarColorsSection
    )
    default Color progressBarStartColor() {
        return new Color(139, 0, 0); // Dark red
    }

    /**
     * Configures the midpoint color for the progress bar.
     *
     * @return the midpoint color of the progress bar.
     */
    @ConfigItem(
            keyName = "progressBarMidColor",
            name = "Midpoint Color",
            description = "Select the color for the midpoint of the progress bar.",
            position = 1,
            section = progressBarColorsSection
    )
    default Color progressBarMidColor() {
        return new Color(204, 102, 0); // Dark orange
    }

    /**
     * Configures the end color for the progress bar.
     *
     * @return the end color of the progress bar.
     */
    @ConfigItem(
            keyName = "progressBarEndColor",
            name = "End Color",
            description = "Select the color for the end of the progress bar.",
            position = 2,
            section = progressBarColorsSection
    )
    default Color progressBarEndColor() {
        return new Color(0, 128, 0); // Dark green
    }

    /**
     * Resets progress bar colors to their default values when toggled.
     */
    @ConfigItem(
            keyName = "resetProgressBarColors",
            name = "Reset Colors",
            description = "Toggle to reset all progress bar colors to their default values.",
            position = 3,
            section = progressBarColorsSection
    )
    default boolean resetProgressBarColors() {
        return false;
    }

    @ConfigSection(
            name = "Notifications",
            description = "Configure notifications when an NPC kill limit is reached.",
            position = 2
    )
    String notificationsSection = "notificationsSection";

    /**
     * Configures whether a notification should be sent when a kill limit is reached.
     *
     * @return true if notifications should be sent when the kill limit is reached, false otherwise
     */
    @ConfigItem(
            keyName = "notifyOnLimit",
            name = "Enable Notifications",
            description = "Notify when a kill limit is reached. Also requires Notify to be enabled for that NPC.",
            position = 0,
            section = notificationsSection
    )
    default boolean notifyOnLimit() {
        return true;
    }

    /**
     * Configures whether chat notifications should be shown when kill limits are reached.
     *
     * @return true if chat notifications should be shown, false otherwise
     */
    @ConfigItem(
            keyName = "showChatNotifications",
            name = "Chat Messages",
            description = "Show notifications about reaching kill limits in the chat window.",
            position = 1,
            section = notificationsSection
    )
    default boolean showChatNotifications() {
        return true; // Default to showing chat notifications
    }

    /**
     * Configures whether the popup notification should be displayed when a kill limit is reached.
     *
     * @return true if the popup should be shown, false otherwise
     */
    @ConfigItem(
            keyName = "showPopup",
            name = "Show Popup",
            description = "Display a popup when the kill limit is reached",
            position = 2,
            section = notificationsSection
    )
    default boolean showPopup() {
        return true;
    }

    /**
     * Configures whether sound alerts should be enabled for notifications.
     *
     * @return true if sound alerts should be enabled, false otherwise
     */
    @ConfigItem(
            keyName = "enableSoundAlerts",
            name = "Sound Alerts",
            description = "Enable sound alerts for notifications.",
            position = 3,
            section = notificationsSection
    )
    default boolean enableSoundAlerts() {
        return true; // Default to enabling sound alerts
    }

    /**
     * Configures the custom notification message displayed when a kill limit is reached.
     *
     * @return the custom notification message
     */
    @ConfigItem(
            keyName = "customNotificationMessage",
            name = "Custom Message",
            description = "Message shown in chat when a kill limit is reached. Use {npc} for the NPC name.",
            position = 4,
            section = notificationsSection
    )
    default String customNotificationMessage() {
        return "Kill limit reached for {npc}"; // Default message
    }

}
