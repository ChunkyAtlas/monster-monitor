package com.monstermonitor.ui;

import com.monstermonitor.MonsterMonitorPlugin;
import com.monstermonitor.data.NpcData;

import net.runelite.client.ui.PluginPanel;

import javax.inject.Inject;
import javax.inject.Singleton;
import javax.swing.*;
import javax.swing.plaf.basic.BasicScrollBarUI;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;

/**
 * Represents the main panel of Monster Monitor.
 * This panel displays a list of NPCs that the player has been tracking, including their kill counts and
 * various options for managing the tracked data, including ignore/monitor status.
 * The panel also includes a title, total kill count display, and scrollable list of NPCs.
 */
@Singleton
public class MonsterMonitorPanel extends PluginPanel {
    private final MonsterMonitorPlugin plugin;
    private final MonsterMonitorSearchBar searchBar;
    private final JPanel npcListPanel;
    private final JPanel fillerBox; // The filler box at the bottom
    private final JLabel totalKillCountLabel;
    private final Map<String, Boolean> dropdownStates = new HashMap<>(); // Stores the state of dropdowns
    private String searchText = "";

    @Inject
    public MonsterMonitorPanel(MonsterMonitorPlugin plugin) {
        this.plugin = plugin;

        setLayout(new BorderLayout());
        Color backgroundColor = new Color(45, 45, 45);
        Color textColor = new Color(200, 200, 200);
        setBackground(backgroundColor);

        // Title Panel setup
        JPanel titlePanel = new JPanel(new BorderLayout());
        titlePanel.setBackground(backgroundColor);

        JLabel titleLabel = new JLabel("Monster Monitor", SwingConstants.CENTER);
        titleLabel.setFont(new Font("Arial", Font.BOLD, 14));
        titleLabel.setForeground(new Color(200, 150, 0));
        titleLabel.setHorizontalAlignment(SwingConstants.CENTER);

        ImageIcon icon = new ImageIcon(getClass().getResource("/net/runelite/client/plugins/MonsterMonitor/icon.png"));
        titleLabel.setIcon(icon);

        totalKillCountLabel = new JLabel("Total kills: 0");
        totalKillCountLabel.setFont(new Font("Arial", Font.BOLD, 12));
        totalKillCountLabel.setForeground(textColor);
        totalKillCountLabel.setHorizontalAlignment(SwingConstants.CENTER);

        titlePanel.add(titleLabel, BorderLayout.NORTH);
        titlePanel.add(totalKillCountLabel, BorderLayout.SOUTH);

        // Add the title panel at the top
        add(titlePanel, BorderLayout.NORTH);

        // Initialize the search bar and add it below the title panel
        searchBar = new MonsterMonitorSearchBar(searchText -> {
            this.searchText = searchText.toLowerCase();
            updatePanel();
        });
        add(searchBar, BorderLayout.CENTER);

        // NPC List Panels setup
        this.npcListPanel = new JPanel(new GridBagLayout());
        this.npcListPanel.setBackground(backgroundColor);
        this.npcListPanel.setBorder(BorderFactory.createEmptyBorder());
        add(npcListPanel, BorderLayout.SOUTH);

        JScrollPane scrollPane = getScrollPane();
        scrollPane.getVerticalScrollBar().setUI(new CustomScrollBarUI(new Color(200, 150, 0)));
        scrollPane.getVerticalScrollBar().setPreferredSize(new Dimension(2, 0));
        scrollPane.getVerticalScrollBar().setUnitIncrement(6);

        this.fillerBox = new JPanel();
        fillerBox.setBackground(backgroundColor); // Same background as the panel (invisible)
        fillerBox.setPreferredSize(new Dimension(0, 200)); // Initial height is large
    }

    /**
     * Captures the current dropdown state for all NPC panels before refreshing.
     */
    private void captureDropdownStates() {
        Component[] components = npcListPanel.getComponents();
        for (Component component : components) {
            if (component instanceof MonsterMonitorBox) {
                MonsterMonitorBox box = (MonsterMonitorBox) component;
                NpcData npcData = box.getNpcData();
                dropdownStates.put(npcData.getNpcName(), box.isDropdownVisible());
            }
        }
    }

    /**
     * Updates the panel by refreshing the list of tracked and ignored NPCs.
     */
    public void updatePanel() {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(this::updatePanel);
            return;
        }
        captureDropdownStates();

        npcListPanel.removeAll();

        List<NpcData> trackedNpcs = new ArrayList<>();
        List<NpcData> ignoredNpcs = new ArrayList<>();
        Set<String> npcNames = new HashSet<>();
        long totalKills = 0;

        for (NpcData npcData : plugin.getTrackedNpcs()) {
            npcNames.add(npcData.getNpcName());
            totalKills += npcData.getTotalKillCount();
            // Apply search filter to both tracked and ignored NPCs
            if (npcData.getNpcName().toLowerCase().contains(searchText)) {
                (npcData.isIgnored() ? ignoredNpcs : trackedNpcs).add(npcData);
            }
        }
        dropdownStates.keySet().retainAll(npcNames);

        Collections.reverse(trackedNpcs);
        Collections.reverse(ignoredNpcs);

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 1.0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(5, 0, 5, 0);

        addNpcBoxes(trackedNpcs, gbc);

        if (!ignoredNpcs.isEmpty()) {
            JLabel ignoredLabel = new JLabel("Ignored NPCs", SwingConstants.CENTER);
            ignoredLabel.setForeground(new Color(180, 180, 180));
            ignoredLabel.setFont(new Font("Arial", Font.BOLD, 12));
            npcListPanel.add(ignoredLabel, gbc);
            gbc.gridy++;

            addNpcBoxes(ignoredNpcs, gbc);
        }

        adjustFillerBox(trackedNpcs.size() + ignoredNpcs.size());
        npcListPanel.add(fillerBox, gbc);

        totalKillCountLabel.setText("Total kills: " + totalKills);
        npcListPanel.revalidate();
        npcListPanel.repaint();

    }

    public void resetSession() {
        dropdownStates.clear();
        npcListPanel.removeAll();
        updatePanel();
    }

    private void addNpcBoxes(List<NpcData> npcs, GridBagConstraints gbc) {
        for (NpcData npcData : npcs) {
            MonsterMonitorBox npcPanel = new MonsterMonitorBox(plugin, npcData, dropdownStates.getOrDefault(npcData.getNpcName(), false));
            npcPanel.setNpcMenu(createContextMenu(npcData));
            npcListPanel.add(npcPanel, gbc);
            gbc.gridy++;
        }
    }

    private void adjustFillerBox(int npcCount) {
        int height = npcCount > 15 ? 0 : Math.max(100, 400 - npcCount * 15);
        fillerBox.setPreferredSize(new Dimension(0, height));
    }

    private JPopupMenu createContextMenu(NpcData npcData) {
        JPopupMenu contextMenu = new JPopupMenu();

        if (!npcData.isIgnored()) {
            contextMenu.add(createMenuItem("Ignore NPC", ev -> plugin.setNpcToIgnore(npcData.getNpcName())));
        }

        JMenu monitorMenu = new JMenu("Monitor");
        for (int preset : new int[]{1, 10, 100, 1000}) {
            monitorMenu.add(createMenuItem(Integer.toString(preset), ev -> plugin.setNpcToMonitor(npcData.getNpcName(), preset)));
        }

        // Add custom limit option
        monitorMenu.add(createMenuItem("Custom...", ev -> {
            int session = plugin.getSessionId();
            String input = JOptionPane.showInputDialog("Enter custom kill limit:");
            if (input == null || session != plugin.getSessionId()) {
                return;
            }
            try {
                int customLimit = parseNonNegative(input);
                plugin.setNpcToMonitor(npcData.getNpcName(), customLimit);
            } catch (NumberFormatException ignored) {
                JOptionPane.showMessageDialog(null, "Please enter a non-negative whole number.", "Invalid Input", JOptionPane.ERROR_MESSAGE);
            }
        }));
        contextMenu.add(monitorMenu);

        contextMenu.add(createMenuItem("Clear NPC Data", ev -> plugin.removeNpcFromLog(npcData.getNpcName())));
        contextMenu.add(createMenuItem("Reset Kill Limit", ev -> plugin.updateNpcData(npcData.getNpcName(), data -> {
            data.setKillLimit(0);
            data.setLimitSet(false);
            data.resetKillCountForLimit();
        })));

        // "Edit NPC Data" option to edit NPC Data from log
        contextMenu.add(createMenuItem("Edit NPC Data", ev -> showEditNpcDataDialog(npcData)));

        // Add Expand All and Collapse All
        contextMenu.addSeparator();
        contextMenu.add(createMenuItem("Collapse All", ev -> setDropdownsVisible(false)));
        contextMenu.add(createMenuItem("Expand All", ev -> setDropdownsVisible(true)));

        return contextMenu;
    }

    private JMenuItem createMenuItem(String text, ActionListener action) {
        JMenuItem item = new JMenuItem(text);
        int session = plugin.getSessionId();
        item.addActionListener(event -> {
            if (session == plugin.getSessionId()) {
                action.actionPerformed(event);
            }
        });
        return item;
    }

    private void showEditNpcDataDialog(NpcData npcData) {
        int session = plugin.getSessionId();
        JPanel panel = new JPanel(new GridLayout(4, 2));

        // Create input fields with current values prefilled
        JLabel npcNameField = new JLabel(String.valueOf(npcData.getNpcName()));
        JTextField totalKillsField = new JTextField(String.valueOf(npcData.getTotalKillCount()));
        JTextField killLimitField = new JTextField(String.valueOf(npcData.getKillLimit()));
        JTextField killsForLimitField = new JTextField(String.valueOf(npcData.getKillCountForLimit()));

        // Add labels and fields to the panel
        panel.add(new JLabel("NPC:"));
        panel.add(npcNameField);
        panel.add(new JLabel("Total Kills:"));
        panel.add(totalKillsField);
        panel.add(new JLabel("Kill Limit:"));
        panel.add(killLimitField);
        panel.add(new JLabel("Kills For Limit:"));
        panel.add(killsForLimitField);

        int result = JOptionPane.showConfirmDialog(null, panel, "Edit NPC Data", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);

        if (result == JOptionPane.OK_OPTION && session == plugin.getSessionId()) {
            try {
                // Parse and set new values if valid
                int totalKills = parseNonNegative(totalKillsField.getText());
                int killLimit = parseNonNegative(killLimitField.getText());
                int killsForLimit = parseNonNegative(killsForLimitField.getText());

                plugin.updateNpcData(npcData.getNpcName(), data -> {
                    if (totalKills != npcData.getTotalKillCount()) {
                        data.setTotalKillCount(totalKills);
                    }
                    if (killLimit != npcData.getKillLimit()) {
                        data.setKillLimit(killLimit);
                        data.setLimitSet(killLimit > 0);
                    }
                    if (killsForLimit != npcData.getKillCountForLimit()) {
                        data.setKillCountForLimit(killsForLimit);
                    }
                });

            } catch (NumberFormatException e) {
                JOptionPane.showMessageDialog(null, "Please enter non-negative whole numbers.", "Invalid Input", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private int parseNonNegative(String text) {
        int value = Integer.parseInt(text.trim());
        if (value < 0) {
            throw new NumberFormatException();
        }
        return value;
    }

    private void setDropdownsVisible(boolean visible) {
        for (Component component : npcListPanel.getComponents()) {
            if (component instanceof MonsterMonitorBox) {
                MonsterMonitorBox box = (MonsterMonitorBox) component;
                box.setDropdownVisible(visible);
            }
        }
        npcListPanel.revalidate();
        npcListPanel.repaint();
    }

    public static class CustomScrollBarUI extends BasicScrollBarUI {
        private final Color arrowColor;

        public CustomScrollBarUI(Color arrowColor) {
            this.arrowColor = arrowColor;
        }

        @Override
        protected void configureScrollBarColors() {
            this.thumbColor = arrowColor;
            this.trackColor = new Color(30, 30, 30);
        }

        @Override
        protected JButton createDecreaseButton(int orientation) {
            return createZeroButton();
        }

        @Override
        protected JButton createIncreaseButton(int orientation) {
            return createZeroButton();
        }

        private JButton createZeroButton() {
            JButton button = new JButton();
            button.setPreferredSize(new Dimension(0, 0));
            return button;
        }
    }
}
