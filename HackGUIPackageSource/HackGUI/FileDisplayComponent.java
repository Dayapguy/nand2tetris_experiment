/********************************************************************************
 * The contents of this file are subject to the GNU General Public License      *
 * (GPL) Version 2 or later (the "License"); you may not use this file except   *
 * in compliance with the License. You may obtain a copy of the License at      *
 * http://www.gnu.org/copyleft/gpl.html                                         *
 *                                                                              *
 * Software distributed under the License is distributed on an "AS IS" basis,   *
 * without warranty of any kind, either expressed or implied. See the License   *
 * for the specific language governing rights and limitations under the         *
 * License.                                                                     *
 *                                                                              *
 * This file was originally developed as part of the software suite that        *
 * supports the book "The Elements of Computing Systems" by Nisan and Schocken, *
 * MIT Press 2005. If you modify the contents of this file, please document and *
 * mark your changes clearly, for the benefit of others.                        *
 ********************************************************************************/

package HackGUI;

import java.awt.*;
import javax.swing.*;
import javax.swing.table.*;
import java.io.*;
import java.util.ArrayList;

/**
 * A component for displaying the contents of a text file in a table format.
 */
public class FileDisplayComponent extends JPanel {

    // The rows of the text file.
    private ArrayList<String> rows = new ArrayList<>();

    // Keep only the latest snapshot and selection if fast-forward outruns Swing.
    private final Object updateLock = new Object();
    private ArrayList<String> pendingRows;
    private Integer pendingSelection;

    // The table for displaying the rows of the file
    private WideTable fileDisplayTable;

    // The scroll pane for this component.
    private JScrollPane scrollPane;

    // The selected row.
    private int selectedRow = -1;

    // The name of the displayed text file.
    private String fileName;

    /**
     * Constructs a new FileDisplayComponent.
     */
    public FileDisplayComponent() {
        jbInit();
    }

    /**
     * Sets the selected row.
     */
    public void setSelectedRow(int row) {
        updateDisplay(null, row);
    }

    /**
     * Deletes the displayed file (from view only).
     */
    public void deleteContent() {
        updateDisplay(new ArrayList<>(), null);
    }

    /**
     * Refreshes the display.
     */
    public synchronized void refresh() {
        setContents(fileName);
    }

    /**
     * Sets the text file to be displayed.
     */
    public synchronized void setContents (String fileName) {
        this.fileName = fileName;
        ArrayList<String> contents = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new FileReader(fileName))) {
            String line;
            while ((line = reader.readLine()) != null)
                contents.add(line);
        } catch (IOException ioe) {
            // A missing file displays as an empty table.
        }
        updateDisplay(contents, null);
    }

    private void updateDisplay(ArrayList<String> contents, Integer selection) {
        synchronized (updateLock) {
            boolean queued = pendingRows != null || pendingSelection != null;
            if (contents != null)
                pendingRows = contents;
            if (selection != null)
                pendingSelection = selection;
            if (!SwingUtilities.isEventDispatchThread()) {
                if (!queued)
                    SwingUtilities.invokeLater(this::applyUpdates);
                return;
            }
        }
        applyUpdates();
    }

    private void applyUpdates() {
        ArrayList<String> contents;
        Integer selection;
        synchronized (updateLock) {
            contents = pendingRows;
            selection = pendingSelection;
            pendingRows = null;
            pendingSelection = null;
        }
        if (contents != null) {
            rows = contents;
            ((FileDisplayTableModel)fileDisplayTable.getModel()).fireTableDataChanged();
        }
        if (selection != null) {
            selectedRow = selection;
            if (selectedRow >= 0 && selectedRow < rows.size()) {
                // Update the viewport's scroll range before centering a newly added row.
                scrollPane.validate();
                Utilities.tableCenterScroll(this, fileDisplayTable, selectedRow);
            }
        }
        repaint();
    }

    /**
     * Sets the size of this component.
     */
    public void updateSize(int width, int height) {
        setSize(width, height);
        scrollPane.setPreferredSize(new Dimension(width, height));
        scrollPane.setSize(width, height);
    }

    // The initialization of this component.
    private void jbInit() {
        setLayout(null);
        fileDisplayTable = new WideTable(new FileDisplayTableModel(), 1000);
        fileDisplayTable.setTableHeader(null);
        fileDisplayTable.setDefaultRenderer(fileDisplayTable.getColumnClass(0), new FileDisplayTableCellRenderer());
        scrollPane = new JScrollPane(fileDisplayTable);

        fileDisplayTable.setRowSelectionAllowed(false);
        fileDisplayTable.setShowHorizontalLines(false);
        fileDisplayTable.setShowVerticalLines(false);

        fileDisplayTable.setFont(Utilities.valueFont);
        setBorder(BorderFactory.createEtchedBorder());

        scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_ALWAYS);
        scrollPane.getHorizontalScrollBar().setUnitIncrement(scrollPane.getHorizontalScrollBar().getBlockIncrement());
        scrollPane.setLocation(0,0);
        scrollPane.setPreferredSize(new Dimension(516, 260));
        scrollPane.setSize(516, 260);
        setSize(516,260);

        this.add(scrollPane, null);
    }

    // A model for the displayed table
    class FileDisplayTableModel extends AbstractTableModel {

        /**
         * Returns the number of columns.
         */
        public int getColumnCount() {
            return 1;
        }

        /**
         * Returns the number of rows.
         */
        public int getRowCount() {
            return rows.size();
        }

        /**
         * Returns the names of the columns.
         */
        public String getColumnName(int col) {
            return "";
        }

        /**
         * Returns the value at a specific row and column.
         */
        public Object getValueAt(int row, int col) {
            return rows.get(row);
        }

        /**
         * Returns true of this table cells are editable, false -
         * otherwise.
         */
        public boolean isCellEditable(int row, int col){
            return false;
        }
    }

    // A cell renderer for the displayed table.
    class FileDisplayTableCellRenderer extends DefaultTableCellRenderer {

        public Component getTableCellRendererComponent
            (JTable table, Object value, boolean selected, boolean focused, int row, int column)
        {

            setForeground(null);
            setBackground(null);

            setRenderer(row, column);
            super.getTableCellRendererComponent(table, value, selected, focused, row, column);

            return this;
        }

        public void setRenderer(int row, int column) {

            if (row == selectedRow)
                setBackground(Color.yellow);
            else
                setBackground(null);
        }
    }
}
