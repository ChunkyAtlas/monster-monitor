package com.monstermonitor.ui;

import com.monstermonitor.MonsterMonitorConfig;
import com.monstermonitor.data.NpcData;

import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.awt.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

/**
 * Represents the overlay used in Monster Monitor.
 * This overlay displays information about tracked NPCs, such as their names and the number of kills
 * towards a specified kill limit, along with a dynamic progress bar.
 */
@Singleton
public class MonsterMonitorOverlay extends Overlay {

    private static final Font TITLE_FONT = new Font("Arial", Font.BOLD, 14);
    private static final Font BAR_FONT = new Font("Arial", Font.BOLD, 12);
    private static final Color TITLE_COLOR = new Color(200, 150, 0);
    private static final Color BAR_BACKGROUND = new Color(60, 60, 60);
    private final AtomicReference<List<ProgressBar>> trackedNpcs = new AtomicReference<>(Collections.emptyList());
    private Font barFont = BAR_FONT;

    private final MonsterMonitorConfig config;

    /**
     * Constructs the MonsterMonitorOverlay and initializes the overlay's properties.
     *
     * @param config The MonsterMonitorConfig instance for user settings.
     */
    @Inject
    public MonsterMonitorOverlay(MonsterMonitorConfig config) {
        this.config = config;
        setPosition(OverlayPosition.TOP_CENTER);
        setLayer(OverlayLayer.ABOVE_SCENE);
        setResizable(true);
        setMovable(true);
        setPriority(55);

    }

    /**
     * Updates the list of tracked NPCs to be displayed on the overlay.
     * Filters out any NPCs that are currently ignored before updating.
     *
     * @param trackedNpcs The list of NPCs to be tracked and displayed.
     */
    public boolean updateOverlayData(List<NpcData> trackedNpcs) {
        List<ProgressBar> filteredNpcs = trackedNpcs.stream()
                .filter(npcData -> npcData.isLimitSet() && npcData.getKillLimit() > 0 && !npcData.isIgnored())
                .map(ProgressBar::new)
                .collect(Collectors.toCollection(ArrayList::new));
        Collections.reverse(filteredNpcs); // Reverse the order to display the most recent NPCs first
        this.trackedNpcs.set(filteredNpcs);
        return !filteredNpcs.isEmpty();
    }

    /**
     * Renders the overlay on the game screen, displaying tracked NPCs and their kill counts.
     *
     * @param graphics The Graphics2D object used for drawing the overlay.
     * @return The dimension of the rendered overlay.
     */
    @Override
    public Dimension render(Graphics2D graphics) {
        Dimension preferredSize = getPreferredSize();
        int overlayWidth = (preferredSize != null && preferredSize.width > 0) ? Math.max(30, preferredSize.width) : 160;

        List<ProgressBar> currentNpcs = trackedNpcs.get();
        if (currentNpcs.isEmpty()) {
            return null;
        }

        int yOffset = 0;

        // Calculate dynamic bar height based on the available space
        int totalBars = currentNpcs.size();
        int availableHeight = (preferredSize != null && preferredSize.height > 0) ? preferredSize.height : 0;
        int barHeight = Math.max(14, Math.min(availableHeight / (totalBars + 1), 30)); // Dynamically scale bar height

        // Render the title if enabled
        if (config.showTitle()) {
            graphics.setFont(TITLE_FONT);
            FontMetrics metrics = graphics.getFontMetrics();
            int titleX = (overlayWidth - metrics.stringWidth("Monster Monitor")) / 2;
            int titleY = yOffset + metrics.getAscent();

            // Draw the title
            graphics.setColor(Color.BLACK);
            graphics.drawString("Monster Monitor", titleX + 1, titleY + 1);
            graphics.setColor(TITLE_COLOR);
            graphics.drawString("Monster Monitor", titleX, titleY);

            yOffset += 20;
        } else {
            yOffset += 10;
        }

        // Render progress bars for each tracked NPC
        int fontSize = Math.max(11, barHeight - 2);
        if (barFont.getSize() != fontSize) {
            barFont = BAR_FONT.deriveFont((float) fontSize);
        }
        graphics.setFont(barFont);
        for (ProgressBar bar : currentNpcs) {
            drawProgressBar(graphics, bar, overlayWidth, barHeight, yOffset);
            yOffset += barHeight + 4; // Increment yOffset for the next bar
        }

        return new Dimension(overlayWidth, yOffset);
    }

    /**
     * Draws a progress bar for a specific NPC's kill progress toward the limit.
     *
     * @param graphics     The Graphics2D object used for drawing.
     * @param bar          The cached NPC progress and color.
     * @param overlayWidth The width of the overlay.
     * @param barHeight    The height of the progress bar.
     * @param yOffset      The vertical offset for drawing the bar.
     */
    private void drawProgressBar(Graphics2D graphics, ProgressBar bar, int overlayWidth, int barHeight, int yOffset) {
        int barWidth = overlayWidth - 10;
        int startX = (overlayWidth - barWidth) / 2;

        // Draw the progress bar background (gray)
        graphics.setColor(BAR_BACKGROUND);
        graphics.fillRect(startX, yOffset, barWidth, barHeight);

        // Draw the filled progress bar
        int filledWidth = (int) (bar.progress * barWidth);
        graphics.setColor(bar.color);
        graphics.fillRect(startX, yOffset, filledWidth, barHeight);

        // Draw a border around the progress bar
        graphics.setColor(Color.BLACK);
        graphics.drawRect(startX, yOffset, barWidth, barHeight);

        // Draw NPC name and progress text
        drawText(graphics, bar, startX, yOffset, barHeight, barWidth);
    }

    /**
     * Interpolates between three colors (customizable) based on a ratio.
     * The color transitions from the start color (0%) to the midpoint color (50%) to the end color (100%).
     *
     * @param ratio The progress ratio (0.0 to 1.0) used to determine the interpolated color.
     * @return The interpolated color corresponding to the given ratio.
     */
    private Color interpolateColor(double ratio) {
        Color startColor = config.progressBarStartColor();
        Color midColor = config.progressBarMidColor();
        Color endColor = config.progressBarEndColor();

        if (ratio <= 0.5) {
            // Interpolate between Start Color and Midpoint Color
            return interpolate(startColor, midColor, ratio * 2);
        } else {
            // Interpolate between Midpoint Color and End Color
            return interpolate(midColor, endColor, (ratio - 0.5) * 2);
        }
    }

    /**
     * Interpolates between two colors based on a given ratio.
     *
     * @param startColor The starting color.
     * @param endColor   The ending color.
     * @param ratio      The interpolation ratio (0.0 to 1.0).
     * @return The interpolated color.
     */
    private Color interpolate(Color startColor, Color endColor, double ratio) {
        int red = (int) (startColor.getRed() * (1 - ratio) + endColor.getRed() * ratio);
        int green = (int) (startColor.getGreen() * (1 - ratio) + endColor.getGreen() * ratio);
        int blue = (int) (startColor.getBlue() * (1 - ratio) + endColor.getBlue() * ratio);

        return new Color(red, green, blue);
    }

    /**
     * Draws the NPC name and kill progress text on top of the progress bar.
     * Dynamically adjusts font size, text alignment, and truncation based on available space.
     *
     * @param graphics         The Graphics2D object used for drawing.
     * @param bar              The cached NPC name and progress text.
     * @param startX           The starting X position for the text.
     * @param yOffset          The vertical offset for drawing the text.
     * @param barHeight        The height of the progress bar.
     * @param barWidth         The width of the progress bar.
     */
    private void drawText(Graphics2D graphics, ProgressBar bar, int startX, int yOffset, int barHeight, int barWidth) {
        FontMetrics metrics = graphics.getFontMetrics();
        int textY = yOffset + ((barHeight + metrics.getAscent() - metrics.getDescent()) / 2);

        // Calculate available width for the NPC name and progress text
        int availableTextWidth = barWidth - 10;

        // NPC Name (Left-aligned)
        String npcName = truncateText(bar.name, availableTextWidth / 2, metrics); // Allocate half width
        graphics.setColor(Color.BLACK);
        graphics.drawString(npcName, startX + 4, textY + 1); // Shadow
        graphics.setColor(Color.LIGHT_GRAY);
        graphics.drawString(npcName, startX + 3, textY);

        // Kill Progress Text (Right-aligned)
        String progressText = formatNumberDynamic(bar, availableTextWidth / 2, metrics);
        int textWidth = metrics.stringWidth(progressText);
        int textX = startX + barWidth - textWidth - 4; // Align to the right
        graphics.setColor(Color.BLACK);
        graphics.drawString(progressText, textX + 1, textY + 1); // Shadow
        graphics.setColor(Color.LIGHT_GRAY);
        graphics.drawString(progressText, textX, textY);
    }

    /**
     * Truncates a string to fit within a specified width, appending an ellipsis if necessary.
     *
     * @param text      The text to truncate.
     * @param maxWidth  The maximum width allowed for the text.
     * @param metrics   The FontMetrics used to measure the text width.
     */
    private String truncateText(String text, int maxWidth, FontMetrics metrics) {
        if (metrics.stringWidth(text) <= maxWidth) {
            return text;
        }

        // Truncate text and add ellipsis
        for (int i = text.length() - 1; i > 0; i--) {
            String truncated = text.substring(0, i) + "...";
            if (metrics.stringWidth(truncated) <= maxWidth) {
                return truncated;
            }
        }
        return metrics.stringWidth("...") <= maxWidth ? "..." : "";
    }

    /**
     * Formats the given number to a more readable string, such as 1k for 1000, without rounding up.
     *
     * @param number The number to format.
     * @return A formatted string representing the number.
     */
    private String formatNumber(int number) {
        if (number < 1_000) {
            return Integer.toString(number);
        }
        int divisor = number >= 1_000_000 ? 1_000_000 : 1_000;
        return number / divisor + "." + number / (divisor / 10) % 10 + (divisor == 1_000_000 ? "m" : "k");
    }

    /**
     * Dynamically formats the kill progress text (e.g., "125/500" or "125K/500K").
     * Expands or truncates the text based on available width.
     *
     * @param bar       The cached full and abbreviated progress text.
     * @param maxWidth  The maximum width allowed for the text.
     * @param metrics   The FontMetrics used to measure the text width.
     * @return A formatted string representing the kill progress, truncated if necessary.
     */
    private String formatNumberDynamic(ProgressBar bar, int maxWidth, FontMetrics metrics) {
        // Check if the full text fits
        if (metrics.stringWidth(bar.fullText) <= maxWidth) {
            return bar.fullText; // Return full text if it fits
        }

        // Use shortened format (e.g., 125K/500K)
        if (metrics.stringWidth(bar.shortText) <= maxWidth) {
            return bar.shortText;
        }

        return metrics.stringWidth("...") <= maxWidth ? "..." : "";
    }

    private class ProgressBar {
        private final String name;
        private final double progress;
        private final Color color;
        private final String fullText;
        private final String shortText;

        private ProgressBar(NpcData data) {
            name = data.getNpcName();
            int current = data.getKillCountForLimit();
            int limit = data.getKillLimit();
            progress = Math.max(0, Math.min(current / (double) limit, 1.0));
            color = interpolateColor(progress);
            fullText = current + "/" + limit;
            shortText = formatNumber(current) + "/" + formatNumber(limit);
        }
    }
}
