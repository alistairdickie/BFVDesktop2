package bfvdesktop2.ui;

import bfvdesktop2.device.IgcFlights;
import bfvdesktop2.device.IgcFlights.Flight;
import bfvdesktop2.device.Vario;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.Timer;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.Dimension;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.prefs.Preferences;

/** Lists the flights stored on an IGC vario, downloads them, and formats the memory. */
final class FlightsDialog extends JDialog implements IgcFlights.Listener {

    private static final int SILENCE_MS = 10000;
    private static final int LIST_MS = 60000;

    private final Vario vario;
    private final Preferences prefs;
    private final IgcFlights igc = new IgcFlights(this);
    private final FlightTable model = new FlightTable();
    private final JTable table = new JTable(model);
    private final JButton refresh = new JButton("Refresh");
    private final JButton download = new JButton("Download");
    private final JButton format = new JButton("Format memory...");
    private final JButton choose = new JButton("Save folder...");
    private final JLabel folder = new JLabel();
    private final JLabel status = new JLabel(" ");
    private final JButton saved = Theme.style(new JButton(), "link");
    private final JPanel savedRow = SettingsPanel.row(new JLabel("Last saved:"), saved, Box.createHorizontalGlue());
    private Path savedFile;
    private final JProgressBar progress = new JProgressBar();
    private final Timer silence = new Timer(SILENCE_MS, e -> igc.cancel("The vario stopped sending. Try again."));
    private final Timer listTimeout = new Timer(LIST_MS, e -> listed());
    private boolean listing;

    FlightsDialog(JFrame owner, Vario vario, Preferences prefs) {
        super(owner, "IGC flights");
        this.vario = vario;
        this.prefs = prefs;
        silence.setRepeats(false);
        listTimeout.setRepeats(false);
        Theme.alignHeadings(table);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getSelectionModel().addListSelectionListener(e -> buttons());
        refresh.addActionListener(e -> readList());
        download.addActionListener(e -> download());
        format.addActionListener(e -> format());
        choose.addActionListener(e -> chooseFolder());
        saved.addActionListener(e -> showSaved());
        saved.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        saved.setMinimumSize(new Dimension(100, saved.getMinimumSize().height)); // cut short if there is no room
        savedRow.setVisible(false);
        folder.setText(folder().toString());
        Theme.style(folder, "muted");
        Theme.style(download, "primary");

        JPanel top = SettingsPanel.row(refresh, SettingsPanel.gap(), download, SettingsPanel.gap(), choose,
                SettingsPanel.gap(), folder, Box.createHorizontalGlue(), format);
        JPanel bottom = new JPanel(new BorderLayout(0, 4));
        bottom.add(status, BorderLayout.NORTH);
        bottom.add(savedRow, BorderLayout.CENTER);
        bottom.add(progress, BorderLayout.SOUTH);
        JPanel all = new JPanel(new BorderLayout(0, 8));
        all.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        all.add(top, BorderLayout.NORTH);
        all.add(new JScrollPane(table), BorderLayout.CENTER);
        all.add(bottom, BorderLayout.SOUTH);
        setContentPane(all);
        setSize(800, 420);
        setLocationRelativeTo(owner);
        buttons();
    }

    /** Show the window with a fresh list. */
    void open() {
        setVisible(true);
        if (!listing && !igc.isDownloading()) {
            readList();
        }
    }

    /** Pass on every line from the vario. */
    void accept(String line) {
        igc.accept(line);
        if (listing && line.startsWith("Vario Start")) { // sent when the list is complete
            listed();
        }
    }

    /** The connection changed. */
    void varioChanged() {
        if (!vario.isConnected()) {
            listing = false;
            listTimeout.stop();
            igc.cancel("The connection was lost.");
        }
        buttons();
    }

    private void buttons() {
        boolean idle = vario.isConnected() && !listing && !igc.isDownloading();
        refresh.setEnabled(idle);
        format.setEnabled(idle);
        download.setEnabled(idle && table.getSelectedRow() >= 0);
        choose.setEnabled(!igc.isDownloading());
        progress.setIndeterminate(listing);
    }

    private void readList() {
        listing = true;
        igc.clear();
        status.setText("Reading the list of flights...");
        vario.command("$BLF*", false);
        listTimeout.restart();
        buttons();
    }

    private void listed() {
        listing = false;
        listTimeout.stop();
        int n = igc.flights().size();
        status.setText(n == 0 ? "No flights found" : n == 1 ? "1 flight" : n + " flights");
        buttons();
    }

    private void download() {
        Flight f = model.flights.get(table.getSelectedRow());
        Path file = folder().resolve(IgcFlights.fileName(f));
        if (!Files.isDirectory(folder())) {
            JOptionPane.showMessageDialog(this, "Choose a save folder first.", "Download", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (Files.exists(file) && JOptionPane.showConfirmDialog(this, "Replace " + file.getFileName() + "?",
                "Download", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
            return;
        }
        if (!vario.isConnected()) {
            return; // lost while the question was open
        }
        igc.expectDownload(file);
        progress.setMaximum(f.sectors() * IgcFlights.SECTOR_BYTES);
        progress.setValue(0);
        status.setText("Downloading " + file.getFileName() + "...");
        vario.command("$BFF " + f.startSector() + "*", false);
        silence.restart();
        buttons();
    }

    private void format() {
        Object[] options = {"Delete all flights", "Cancel"};
        if (JOptionPane.showOptionDialog(this, SettingsPanel.message("This permanently deletes every flight stored "
                        + "on the vario. It cannot be undone.\n\nIt can take up to 100 seconds, and the vario then "
                        + "restarts. Do not turn it off while it is working."), "Format memory",
                JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[1]) == 0
                && vario.isConnected()) {
            vario.command("$BXF*", false);
            igc.clear();
            status.setText("Formatting. This can take up to 100 seconds, then the vario restarts.");
        }
    }

    private Path folder() {
        return Path.of(prefs.get("igcDir", System.getProperty("user.home")));
    }

    private void chooseFolder() {
        JFileChooser c = new JFileChooser(folder().toFile());
        c.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (c.showDialog(this, "Select") == JFileChooser.APPROVE_OPTION) {
            prefs.put("igcDir", c.getSelectedFile().getPath());
            folder.setText(folder().toString());
        }
    }

    private void showSaved() {
        ShowInFolder.show(savedFile, problem -> JOptionPane.showMessageDialog(this, SettingsPanel.message(problem),
                "IGC flights", JOptionPane.WARNING_MESSAGE));
    }

    @Override
    public void flightsChanged() {
        model.flights = igc.flights();
        model.fireTableDataChanged();
    }

    @Override
    public void downloadProgress(long bytes) {
        progress.setValue((int) bytes);
        silence.restart();
    }

    @Override
    public void downloadEnded(Path file, String problem) {
        silence.stop();
        progress.setValue(problem == null ? progress.getMaximum() : 0);
        status.setText(problem == null ? "Download finished" : problem);
        if (problem == null) {
            savedFile = file;
            saved.setText(file.toString());
            saved.setToolTipText("Show " + file + " in its folder");
            savedRow.setVisible(true);
        }
        buttons();
    }

    private static final class FlightTable extends AbstractTableModel {
        private static final String[] COLUMNS = {"File name", "File number", "Approx. duration", "Start sector", "Sectors"};
        private List<Flight> flights = List.of();

        @Override
        public int getRowCount() {
            return flights.size();
        }

        @Override
        public int getColumnCount() {
            return COLUMNS.length;
        }

        @Override
        public String getColumnName(int column) {
            return COLUMNS[column];
        }

        @Override
        public Object getValueAt(int row, int column) {
            Flight f = flights.get(row);
            return switch (column) {
                case 0 -> f.name();
                case 1 -> f.number();
                case 2 -> f.duration();
                case 3 -> f.startSector();
                default -> f.sectors();
            };
        }
    }
}
