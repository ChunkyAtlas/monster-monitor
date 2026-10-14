package com.monstermonitor.ui;

import com.monstermonitor.MonsterMonitorPlugin;
import com.monstermonitor.data.NpcData;

import lombok.Getter;
import javax.swing.*;
import java.awt.*;
import java.util.function.Consumer;

/**
 * Represents a UI component (box) in Monster Monitor that displays information
 * about a specific NPC. The box shows the NPC's name, kill count, and provides options to
 * set kill limits, enable notifications, and other related settings.
 * This component also supports expanding and collapsing additional options via a dropdown.
 */
public class MonsterMonitorBox extends JPanel
{
    private static final Font OPTION_FONT = new Font("SansSerif", Font.BOLD, 11);
    private final MonsterMonitorPlugin plugin;
    @Getter
    private final NpcData npcData;
    private final int sessionId;
    @Getter
    private boolean dropdownVisible;
    private final JPanel optionsPanel;
    private JButton toggleButton;
    private JCheckBox setLimitCheckbox;
    private JSpinner limitSpinner;
    private JCheckBox notifyCheckbox;
    private boolean updatingControls;

    /**
     * Constructs the MonsterMonitorBox component and initializes its UI elements.
     *
     * @param plugin The MonsterMonitorPlugin instance that this box is part of.
     * @param npcData The NpcData associated with the NPC displayed in this box.
     * @param initialDropdownState The initial state of the dropdown (expanded or collapsed).
     */
    public MonsterMonitorBox(MonsterMonitorPlugin plugin, NpcData npcData, boolean initialDropdownState)
    {
        this.plugin = plugin;
        this.npcData = npcData;
        this.sessionId = plugin.getSessionId();
        this.dropdownVisible = initialDropdownState;

        setLayout(new BorderLayout());
        setBackground(new Color(60, 60, 60));
        setBorder(BorderFactory.createLineBorder(Color.GRAY));

        add(createNpcNameLabel(), BorderLayout.WEST);
        add(createToggleButton(), BorderLayout.EAST);

        // Create the options panel
        optionsPanel = createOptionsPanel();
        if (dropdownVisible) {
            add(optionsPanel, BorderLayout.SOUTH);
        }

        // Set the initial state of the checkbox and other UI elements
        updateOptionStateBasedOnIgnored();
    }

    /**
     * Creates the NPC name label displaying the NPC's name and kill count.
     *
     * @return The JLabel for the NPC's name.
     */
    private JLabel createNpcNameLabel()
    {
        JLabel npcNameLabel = new JLabel(npcData.getNpcName() + " x " + npcData.getTotalKillCount());
        npcNameLabel.setForeground(new Color(200, 200, 200));
        npcNameLabel.setFont(new Font("Arial", Font.BOLD, 12));
        npcNameLabel.setHorizontalAlignment(SwingConstants.LEFT);
        npcNameLabel.setBorder(BorderFactory.createEmptyBorder(2, 5, 2, 5));
        return npcNameLabel;
    }

    /**
     * Creates the toggle button for expanding or collapsing the options panel.
     *
     * @return The JButton used to toggle the dropdown visibility.
     */
    private JButton createToggleButton()
    {
        toggleButton = new JButton(dropdownVisible ? "▲" : "▼");
        toggleButton.setPreferredSize(new Dimension(16, 16));
        toggleButton.setBorder(BorderFactory.createEmptyBorder());
        toggleButton.setContentAreaFilled(false);
        toggleButton.setFocusPainted(false);
        toggleButton.setForeground(new Color(200, 150, 0));

        toggleButton.addActionListener(e -> setDropdownVisible(!dropdownVisible));
        return toggleButton;
    }

    /**
     * Creates the options panel that allows users to set a kill limit, enable notifications,
     * and interact with other related settings for the NPC.
     *
     * @return A JPanel containing the options controls.
     */
    private JPanel createOptionsPanel()
    {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(new Color(60, 60, 60));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(2, 2, 2, 2);

        setLimitCheckbox = createSetLimitCheckbox();
        limitSpinner = createLimitSpinner();
        notifyCheckbox = createNotifyCheckbox();

        gbc.gridx = 0;
        gbc.weightx = 0.1;
        panel.add(setLimitCheckbox, gbc);

        gbc.gridx = 1;
        gbc.weightx = 0.3;
        panel.add(limitSpinner, gbc);

        gbc.gridx = 2;
        gbc.weightx = 0.1;
        panel.add(notifyCheckbox, gbc);

        return panel;
    }

    /**
     * Creates the checkbox to set a kill limit.
     *
     * @return A JCheckBox to enable or disable kill limit.
     */
    private JCheckBox createSetLimitCheckbox()
    {
        JCheckBox checkBox = createCheckbox("Set Limit", npcData.isLimitSet());
        checkBox.addActionListener(e -> handleSetLimitCheckbox());
        return checkBox;
    }

    /**
     * Creates the spinner to adjust the kill limit.
     *
     * @return A JSpinner for selecting the kill limit.
     */
    private JSpinner createLimitSpinner()
    {
        JSpinner spinner = new JSpinner(new SpinnerNumberModel(npcData.getKillLimit(), 0, Integer.MAX_VALUE, 1));
        spinner.setPreferredSize(new Dimension(70, 20));
        spinner.setMaximumSize(new Dimension(90, 20));
        spinner.setFont(OPTION_FONT);
        spinner.addChangeListener(e -> {
            if (updatingControls) {
                return;
            }
            int limit = (Integer) spinner.getValue();
            updateNpcData(data -> data.setKillLimit(limit));
        });
        return spinner;
    }

    /**
     * Creates the checkbox to enable notifications for reaching the kill limit.
     *
     * @return A JCheckBox to enable or disable notifications.
     */
    private JCheckBox createNotifyCheckbox()
    {
        JCheckBox checkBox = createCheckbox("Notify", npcData.isNotifyOnLimit());
        checkBox.addActionListener(e -> {
            boolean notify = checkBox.isSelected();
            updateNpcData(data -> data.setNotifyOnLimit(notify));
        });
        return checkBox;
    }

    private JCheckBox createCheckbox(String text, boolean selected) {
        JCheckBox checkBox = new JCheckBox(text, selected);
        checkBox.setForeground(Color.LIGHT_GRAY);
        checkBox.setBackground(new Color(60, 60, 60));
        checkBox.setFont(OPTION_FONT);
        return checkBox;
    }

    /**
     * Handles the action when the set limit checkbox is toggled.
     */
    private void handleSetLimitCheckbox()
    {
        boolean isChecked = setLimitCheckbox.isSelected();
        limitSpinner.setEnabled(isChecked);
        notifyCheckbox.setEnabled(isChecked);

        updatingControls = true;
        if (!isChecked) {
            limitSpinner.setValue(0); // Reset the spinner to 0
            notifyCheckbox.setSelected(false); // Uncheck notify
        } else if ((Integer) limitSpinner.getValue() == 0) {
            limitSpinner.setValue(10);
        }
        updatingControls = false;

        int limit = (Integer) limitSpinner.getValue();
        updateNpcData(data -> {
            data.setLimitSet(isChecked);
            data.setKillLimit(limit);
            if (!isChecked) {
                data.setNotifyOnLimit(false);
                data.resetKillCountForLimit();
            }
        });
    }

    private void updateNpcData(Consumer<NpcData> update) {
        if (sessionId == plugin.getSessionId()) {
            plugin.updateNpcData(npcData.getNpcName(), update);
        }
    }

    public void setNpcMenu(JPopupMenu menu) {
        setComponentPopupMenu(menu);
        optionsPanel.setInheritsPopupMenu(true);
        inheritContextMenu(this);
        inheritContextMenu(optionsPanel);
    }

    private void inheritContextMenu(Container parent) {
        for (Component child : parent.getComponents()) {
            if (child instanceof JComponent) {
                ((JComponent) child).setInheritsPopupMenu(true);
            }
            if (child instanceof Container) {
                inheritContextMenu((Container) child);
            }
        }
    }

    /**
     * Disables or enables option controls based on whether the NPC is ignored.
     */
    private void updateOptionStateBasedOnIgnored() {
        boolean isIgnored = npcData.isIgnored();
        setLimitCheckbox.setEnabled(!isIgnored);
        limitSpinner.setEnabled(!isIgnored && npcData.isLimitSet());
        notifyCheckbox.setEnabled(!isIgnored && npcData.isLimitSet());

        setBackground(isIgnored ? new Color(50, 50, 50) : new Color(60, 60, 60));
        toggleButton.setBackground(isIgnored ? new Color(50, 50, 50) : new Color(60, 60, 60));
        toggleButton.setForeground(isIgnored ? Color.GRAY : new Color(200, 150, 0));

    }

    /**
     * Sets the visibility of the dropdown options panel to the specified state.
     *
     * @param visible True to make the dropdown visible, false to hide it.
     */
    public void setDropdownVisible(boolean visible)
    {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> setDropdownVisible(visible));
            return;
        }
        if (visible == dropdownVisible) {
            return;
        }
        if (visible) {
            add(optionsPanel, BorderLayout.SOUTH);
        } else {
            remove(optionsPanel);
        }
        dropdownVisible = visible;
        toggleButton.setText(visible ? "▲" : "▼");
        revalidate();
        repaint();
        if (getParent() != null) {
            getParent().revalidate();
            getParent().repaint();
        }
    }
}
