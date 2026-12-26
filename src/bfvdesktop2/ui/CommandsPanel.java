package bfvdesktop2.ui;

import bfvdesktop2.device.Command;
import bfvdesktop2.device.Vario;

import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JOptionPane;
import javax.swing.JLabel;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.util.List;

/** Choose a command, fill in its parameters, and send it. */
final class CommandsPanel extends Card {

    private final Vario vario;
    private final JComboBox<Command> commands = new JComboBox<>();
    private final JTextField params = new JTextField(14);
    private final JButton send = new JButton("Send");

    CommandsPanel(Vario vario) {
        super(new BorderLayout());
        this.vario = vario;
        commands.addActionListener(e -> showParams());
        params.setToolTipText("Parameters, for commands that take them");
        params.addActionListener(e -> send());
        send.addActionListener(e -> send());
        commands.setMinimumSize(new Dimension(120, commands.getMinimumSize().height));
        params.setMinimumSize(new Dimension(70, params.getMinimumSize().height));
        add(SettingsPanel.row(Theme.style(new JLabel("Commands"), "heading"), SettingsPanel.gap(), SettingsPanel.gap(),
                commands, SettingsPanel.gap(), params, SettingsPanel.gap(), send));
        refresh();
    }

    void refresh() {
        List<Command> usable = Command.ALL.stream().filter(c -> c.worksOn(vario.version())).toList();
        if (commands.getItemCount() != usable.size()) {
            commands.setModel(new DefaultComboBoxModel<>(usable.toArray(new Command[0])));
            showParams();
        }
        send.setEnabled(vario.isConnected());
    }

    private void showParams() {
        Command c = (Command) commands.getSelectedItem();
        boolean takesParams = c != null && c.params() != null;
        params.setText(takesParams ? c.params() : "");
        params.setEnabled(takesParams);
    }

    private void send() {
        Command c = (Command) commands.getSelectedItem();
        if (c == null || !vario.isConnected()) {
            return;
        }
        if (!params.getText().matches("[0-9 ]*")) {
            JOptionPane.showMessageDialog(this, "Use numbers separated by spaces.", c.label(),
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        String line = c.line(params.getText());
        if (line.length() > 80) { // the vario's buffer holds 84
            JOptionPane.showMessageDialog(this, "That is too long for the vario. Use fewer numbers.", c.label(),
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (c.confirm() != null && JOptionPane.showConfirmDialog(this, SettingsPanel.message(c.confirm()), c.label(),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) {
            return;
        }
        if (c.code().equals("BVU") || c.code().equals("BVD")) {
            vario.volume(line);
        } else {
            vario.command(line, false);
        }
    }
}
