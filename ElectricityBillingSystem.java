import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class ElectricityBillingSystem extends JFrame {

    private static final String DATA_FILE = "bills_data.csv";

    // Palette
    private static final Color SIDEBAR_BG = new Color(15, 23, 42);
    private static final Color MAIN_BG = new Color(241, 245, 249);
    private static final Color CARD_BG = Color.WHITE;
    private static final Color ACCENT = new Color(14, 165, 233);
    private static final Color ACCENT_DARK = new Color(2, 132, 199);
    private static final Color SUCCESS = new Color(22, 163, 74);
    private static final Color DANGER = new Color(220, 38, 38);
    private static final Color TEXT_PRIMARY = new Color(15, 23, 42);
    private static final Color TEXT_MUTED = new Color(100, 116, 139);

    private static class BillRecord {
        String billId;
        String consumerName;
        String meterNo;
        String category; // Domestic or Commercial
        int prevReading;
        int currReading;
        int units;
        double energyCharge;
        double fixedCharge;
        double dutyTax;
        double totalAmount;
        String status; // Unpaid or Paid
        String billingDate;

        String toCsv() {
            return String.join(",",
                    escape(billId), escape(consumerName), escape(meterNo), escape(category),
                    String.valueOf(prevReading), String.valueOf(currReading), String.valueOf(units),
                    String.format("%.2f", energyCharge), String.format("%.2f", fixedCharge),
                    String.format("%.2f", dutyTax), String.format("%.2f", totalAmount),
                    escape(status), escape(billingDate));
        }

        static BillRecord fromCsv(String line) {
            String[] p = line.split(",", -1);
            if (p.length < 13) return null;
            BillRecord r = new BillRecord();
            r.billId = unescape(p[0]);
            r.consumerName = unescape(p[1]);
            r.meterNo = unescape(p[2]);
            r.category = unescape(p[3]);
            r.prevReading = Integer.parseInt(p[4]);
            r.currReading = Integer.parseInt(p[5]);
            r.units = Integer.parseInt(p[6]);
            r.energyCharge = Double.parseDouble(p[7]);
            r.fixedCharge = Double.parseDouble(p[8]);
            r.dutyTax = Double.parseDouble(p[9]);
            r.totalAmount = Double.parseDouble(p[10]);
            r.status = unescape(p[11]);
            r.billingDate = unescape(p[12]);
            return r;
        }

        private static String escape(String s) {
            return s.replace(",", ";");
        }

        private static String unescape(String s) {
            return s;
        }
    }

    private final List<BillRecord> records = new ArrayList<>();
    private DefaultTableModel tableModel;
    private TableRowSorter<DefaultTableModel> sorter;
    private JTable table;

    // Form fields
    private JTextField txtName;
    private JTextField txtMeter;
    private JComboBox<String> cmbCategory;
    private JTextField txtPrev;
    private JTextField txtCurr;

    // Live breakdown labels
    private JLabel lblUnitsPreview;
    private JLabel lblEnergyPreview;
    private JLabel lblFixedPreview;
    private JLabel lblTaxPreview;
    private JLabel lblTotalPreview;

    // KPI labels
    private JLabel lblKpiBills;
    private JLabel lblKpiUnits;
    private JLabel lblKpiRevenue;
    private JLabel lblKpiPending;

    private JTextField txtSearch;

    public ElectricityBillingSystem() {
        setTitle("VoltDesk — Electricity Bill Calculation & Management System");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1200, 740);
        setLocationRelativeTo(null);

        applyLookAndFeel();
        loadFromCsv();
        initLayout();
        refreshTableAndStats();
    }

    private void applyLookAndFeel() {
        try {
            for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    UIManager.setLookAndFeel(info.getClassName());
                    break;
                }
            }
        } catch (Exception ignored) {
        }
        UIManager.put("Table.rowHeight", 34);
        UIManager.put("Table.font", new Font("SansSerif", Font.PLAIN, 13));
        UIManager.put("TableHeader.font", new Font("SansSerif", Font.BOLD, 13));
    }

    private void initLayout() {
        setLayout(new BorderLayout());
        add(buildSidebar(), BorderLayout.WEST);

        JPanel content = new JPanel(new BorderLayout(16, 16));
        content.setBackground(MAIN_BG);
        content.setBorder(new EmptyBorder(18, 18, 18, 18));

        content.add(buildHeader(), BorderLayout.NORTH);
        content.add(buildCenterSplit(), BorderLayout.CENTER);

        add(content, BorderLayout.CENTER);
    }

    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel();
        sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
        sidebar.setBackground(SIDEBAR_BG);
        sidebar.setPreferredSize(new Dimension(220, 0));
        sidebar.setBorder(new EmptyBorder(24, 18, 24, 18));

        JLabel brand = new JLabel("⚡ VoltDesk");
        brand.setFont(new Font("SansSerif", Font.BOLD, 22));
        brand.setForeground(Color.WHITE);
        brand.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel subtitle = new JLabel("Utility Billing Suite");
        subtitle.setFont(new Font("SansSerif", Font.PLAIN, 12));
        subtitle.setForeground(new Color(148, 163, 184));
        subtitle.setAlignmentX(Component.LEFT_ALIGNMENT);

        sidebar.add(brand);
        sidebar.add(Box.createVerticalStrut(4));
        sidebar.add(subtitle);
        sidebar.add(Box.createVerticalStrut(28));

        String[] slabNotes = {
                "Domestic Slabs",
                "• 0–100 u: ₹3.50/u",
                "• 101–300 u: ₹5.00/u",
                "• >300 u: ₹7.00/u",
                "• Fixed: ₹75 | Tax: 8%",
                "",
                "Commercial Slabs",
                "• 0–100 u: ₹6.00/u",
                "• 101–300 u: ₹8.50/u",
                "• >300 u: ₹10.50/u",
                "• Fixed: ₹180 | Tax: 15%"
        };
        for (String line : slabNotes) {
            JLabel lbl = new JLabel(line);
            boolean heading = line.endsWith("Slabs");
            lbl.setFont(new Font("SansSerif", heading ? Font.BOLD : Font.PLAIN, heading ? 13 : 12));
            lbl.setForeground(heading ? new Color(125, 211, 252) : new Color(203, 213, 225));
            lbl.setAlignmentX(Component.LEFT_ALIGNMENT);
            sidebar.add(lbl);
            sidebar.add(Box.createVerticalStrut(5));
        }

        sidebar.add(Box.createVerticalGlue());

        JButton btnSample = createFlatButton("Load Sample Data", new Color(30, 41, 59), Color.WHITE);
        btnSample.setAlignmentX(Component.LEFT_ALIGNMENT);
        btnSample.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        btnSample.addActionListener(e -> loadSampleData());
        sidebar.add(btnSample);

        return sidebar;
    }

    private JPanel buildHeader() {
        JPanel wrapper = new JPanel(new BorderLayout(0, 14));
        wrapper.setOpaque(false);

        JPanel topRow = new JPanel(new BorderLayout());
        topRow.setOpaque(false);

        JLabel title = new JLabel("Electricity Billing & Consumer Dashboard");
        title.setFont(new Font("SansSerif", Font.BOLD, 22));
        title.setForeground(TEXT_PRIMARY);

        JLabel dateLbl = new JLabel("Date: " + LocalDate.now());
        dateLbl.setFont(new Font("SansSerif", Font.PLAIN, 13));
        dateLbl.setForeground(TEXT_MUTED);

        topRow.add(title, BorderLayout.WEST);
        topRow.add(dateLbl, BorderLayout.EAST);

        JPanel kpiGrid = new JPanel(new GridLayout(1, 4, 14, 0));
        kpiGrid.setOpaque(false);

        lblKpiBills = new JLabel("0");
        lblKpiUnits = new JLabel("0 u");
        lblKpiRevenue = new JLabel("₹0.00");
        lblKpiPending = new JLabel("₹0.00");

        kpiGrid.add(createKpiCard("Total Bills", lblKpiBills, ACCENT));
        kpiGrid.add(createKpiCard("Units Consumed", lblKpiUnits, new Color(79, 70, 229)));
        kpiGrid.add(createKpiCard("Total Billed", lblKpiRevenue, SUCCESS));
        kpiGrid.add(createKpiCard("Pending Dues", lblKpiPending, DANGER));

        wrapper.add(topRow, BorderLayout.NORTH);
        wrapper.add(kpiGrid, BorderLayout.CENTER);
        return wrapper;
    }

    private JPanel createKpiCard(String label, JLabel valueLabel, Color accentColor) {
        JPanel card = createCard();
        card.setLayout(new BorderLayout(4, 4));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 4, 0, 0, accentColor),
                new EmptyBorder(12, 14, 12, 14)
        ));

        JLabel lbl = new JLabel(label);
        lbl.setFont(new Font("SansSerif", Font.PLAIN, 12));
        lbl.setForeground(TEXT_MUTED);

        valueLabel.setFont(new Font("SansSerif", Font.BOLD, 20));
        valueLabel.setForeground(TEXT_PRIMARY);

        card.add(lbl, BorderLayout.NORTH);
        card.add(valueLabel, BorderLayout.CENTER);
        return card;
    }

    private JSplitPane buildCenterSplit() {
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, buildCalculatorCard(), buildTableCard());
        split.setDividerLocation(360);
        split.setDividerSize(10);
        split.setOpaque(false);
        split.setBorder(null);
        return split;
    }

    private JPanel buildCalculatorCard() {
        JPanel card = createCard();
        card.setLayout(new BorderLayout(0, 12));
        card.setBorder(new EmptyBorder(18, 18, 18, 18));

        JLabel heading = new JLabel("New Meter Reading & Bill");
        heading.setFont(new Font("SansSerif", Font.BOLD, 16));
        heading.setForeground(TEXT_PRIMARY);
        card.add(heading, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridLayout(10, 1, 6, 4));
        form.setOpaque(false);

        txtName = new JTextField();
        txtMeter = new JTextField();
        cmbCategory = new JComboBox<>(new String[]{"Domestic", "Commercial"});
        txtPrev = new JTextField();
        txtCurr = new JTextField();

        form.add(fieldLabel("Consumer Name"));
        form.add(txtName);
        form.add(fieldLabel("Meter Number"));
        form.add(txtMeter);
        form.add(fieldLabel("Connection Category"));
        form.add(cmbCategory);
        form.add(fieldLabel("Previous Reading (kWh)"));
        form.add(txtPrev);
        form.add(fieldLabel("Current Reading (kWh)"));
        form.add(txtCurr);

        JPanel bottomStack = new JPanel(new BorderLayout(0, 10));
        bottomStack.setOpaque(false);
        bottomStack.add(form, BorderLayout.NORTH);
        bottomStack.add(buildBreakdownBox(), BorderLayout.CENTER);

        JPanel actions = new JPanel(new GridLayout(1, 2, 8, 0));
        actions.setOpaque(false);

        JButton btnPreview = createFlatButton("Calculate", new Color(226, 232, 240), TEXT_PRIMARY);
        JButton btnSave = createFlatButton("Generate Bill", ACCENT, Color.WHITE);

        btnPreview.addActionListener(e -> previewCalculation(true));
        btnSave.addActionListener(e -> generateAndSaveBill());

        actions.add(btnPreview);
        actions.add(btnSave);
        bottomStack.add(actions, BorderLayout.SOUTH);

        card.add(bottomStack, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildBreakdownBox() {
        JPanel box = new JPanel(new GridLayout(5, 2, 4, 4));
        box.setBackground(new Color(248, 250, 252));
        box.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(226, 232, 240)),
                new EmptyBorder(10, 12, 10, 12)
        ));

        lblUnitsPreview = new JLabel("0 u");
        lblEnergyPreview = new JLabel("₹0.00");
        lblFixedPreview = new JLabel("₹0.00");
        lblTaxPreview = new JLabel("₹0.00");
        lblTotalPreview = new JLabel("₹0.00");
        lblTotalPreview.setFont(new Font("SansSerif", Font.BOLD, 14));
        lblTotalPreview.setForeground(ACCENT_DARK);

        box.add(muted("Units:"));
        box.add(right(lblUnitsPreview));
        box.add(muted("Energy Charge:"));
        box.add(right(lblEnergyPreview));
        box.add(muted("Fixed Charge:"));
        box.add(right(lblFixedPreview));
        box.add(muted("Duty / Tax:"));
        box.add(right(lblTaxPreview));
        box.add(bold("Total Payable:"));
        box.add(right(lblTotalPreview));

        return box;
    }

    private JPanel buildTableCard() {
        JPanel card = createCard();
        card.setLayout(new BorderLayout(0, 12));
        card.setBorder(new EmptyBorder(18, 18, 18, 18));

        JPanel topBar = new JPanel(new BorderLayout(10, 0));
        topBar.setOpaque(false);

        JLabel heading = new JLabel("Billing Ledger");
        heading.setFont(new Font("SansSerif", Font.BOLD, 16));
        heading.setForeground(TEXT_PRIMARY);

        txtSearch = new JTextField();
        txtSearch.setPreferredSize(new Dimension(220, 32));
        txtSearch.setToolTipText("Filter by consumer, meter, or status");
        txtSearch.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { applyFilter(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { applyFilter(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { applyFilter(); }
        });

        topBar.add(heading, BorderLayout.WEST);
        topBar.add(txtSearch, BorderLayout.EAST);

        String[] cols = {"Bill ID", "Consumer", "Meter", "Type", "Units", "Total (₹)", "Status", "Date"};
        tableModel = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        table = new JTable(tableModel);
        sorter = new TableRowSorter<>(tableModel);
        table.setRowSorter(sorter);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getColumnModel().getColumn(6).setCellRenderer(new StatusRenderer());

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(226, 232, 240)));

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        footer.setOpaque(false);

        JButton btnReceipt = createFlatButton("View Receipt", new Color(226, 232, 240), TEXT_PRIMARY);
        JButton btnMarkPaid = createFlatButton("Mark Paid", SUCCESS, Color.WHITE);
        JButton btnDelete = createFlatButton("Delete", DANGER, Color.WHITE);

        btnReceipt.addActionListener(e -> showSelectedReceipt());
        btnMarkPaid.addActionListener(e -> markSelectedPaid());
        btnDelete.addActionListener(e -> deleteSelectedRecord());

        footer.add(btnReceipt);
        footer.add(btnMarkPaid);
        footer.add(btnDelete);

        card.add(topBar, BorderLayout.NORTH);
        card.add(scroll, BorderLayout.CENTER);
        card.add(footer, BorderLayout.SOUTH);
        return card;
    }

    private BillRecord computeBill(String name, String meter, String category, int prev, int curr) {
        int units = curr - prev;
        boolean commercial = "Commercial".equalsIgnoreCase(category);

        double energy = 0;
        int rem = units;
        double s1 = commercial ? 6.0 : 3.5;
        double s2 = commercial ? 8.5 : 5.0;
        double s3 = commercial ? 10.5 : 7.0;

        int u1 = Math.min(rem, 100);
        energy += u1 * s1;
        rem -= u1;

        if (rem > 0) {
            int u2 = Math.min(rem, 200);
            energy += u2 * s2;
            rem -= u2;
        }
        if (rem > 0) {
            energy += rem * s3;
        }

        double fixed = commercial ? 180.0 : 75.0;
        double taxRate = commercial ? 0.15 : 0.08;
        double tax = (energy + fixed) * taxRate;
        double total = energy + fixed + tax;

        BillRecord r = new BillRecord();
        r.billId = "BILL-" + (1000 + records.size() + 1);
        r.consumerName = name.trim();
        r.meterNo = meter.trim();
        r.category = category;
        r.prevReading = prev;
        r.currReading = curr;
        r.units = units;
        r.energyCharge = energy;
        r.fixedCharge = fixed;
        r.dutyTax = tax;
        r.totalAmount = total;
        r.status = "Unpaid";
        r.billingDate = LocalDate.now().toString();
        return r;
    }

    private BillRecord previewCalculation(boolean showAlertOnError) {
        String name = txtName.getText().trim();
        String meter = txtMeter.getText().trim();
        if (name.isEmpty() || meter.isEmpty()) {
            if (showAlertOnError) {
                JOptionPane.showMessageDialog(this, "Enter consumer name and meter number.");
            }
            return null;
        }
        int prev, curr;
        try {
            prev = Integer.parseInt(txtPrev.getText().trim());
            curr = Integer.parseInt(txtCurr.getText().trim());
        } catch (NumberFormatException ex) {
            if (showAlertOnError) {
                JOptionPane.showMessageDialog(this, "Readings must be valid whole numbers.");
            }
            return null;
        }
        if (prev < 0 || curr < prev) {
            if (showAlertOnError) {
                JOptionPane.showMessageDialog(this, "Current reading must be greater than or equal to previous reading.");
            }
            return null;
        }

        BillRecord draft = computeBill(name, meter, (String) cmbCategory.getSelectedItem(), prev, curr);
        lblUnitsPreview.setText(draft.units + " u");
        lblEnergyPreview.setText(String.format("₹%.2f", draft.energyCharge));
        lblFixedPreview.setText(String.format("₹%.2f", draft.fixedCharge));
        lblTaxPreview.setText(String.format("₹%.2f", draft.dutyTax));
        lblTotalPreview.setText(String.format("₹%.2f", draft.totalAmount));
        return draft;
    }

    private void generateAndSaveBill() {
        BillRecord draft = previewCalculation(true);
        if (draft == null) return;
        records.add(draft);
        saveToCsv();
        refreshTableAndStats();
        clearForm();
        JOptionPane.showMessageDialog(this, "Generated " + draft.billId + " for " + draft.consumerName);
    }

    private int getSelectedModelRow() {
        int viewRow = table.getSelectedRow();
        if (viewRow == -1) {
            JOptionPane.showMessageDialog(this, "Select a bill row first.");
            return -1;
        }
        return table.convertRowIndexToModel(viewRow);
    }

    private void markSelectedPaid() {
        int idx = getSelectedModelRow();
        if (idx == -1) return;
        records.get(idx).status = "Paid";
        saveToCsv();
        refreshTableAndStats();
    }

    private void deleteSelectedRecord() {
        int idx = getSelectedModelRow();
        if (idx == -1) return;
        records.remove(idx);
        saveToCsv();
        refreshTableAndStats();
    }

    private void showSelectedReceipt() {
        int idx = getSelectedModelRow();
        if (idx == -1) return;
        BillRecord r = records.get(idx);
        String receipt = String.format(
                "==============================\n" +
                "        VOLTDESK RECEIPT      \n" +
                "==============================\n" +
                "Bill ID      : %s\n" +
                "Date         : %s\n" +
                "Consumer     : %s\n" +
                "Meter No     : %s\n" +
                "Category     : %s\n" +
                "Readings     : %d -> %d (%d u)\n" +
                "Energy Charge: ₹%.2f\n" +
                "Fixed Charge : ₹%.2f\n" +
                "Duty / Tax   : ₹%.2f\n" +
                "Total Amount : ₹%.2f\n" +
                "Status       : %s\n" +
                "==============================",
                r.billId, r.billingDate, r.consumerName, r.meterNo, r.category,
                r.prevReading, r.currReading, r.units, r.energyCharge,
                r.fixedCharge, r.dutyTax, r.totalAmount, r.status
        );
        JTextArea area = new JTextArea(receipt);
        area.setFont(new Font("Monospaced", Font.PLAIN, 12));
        area.setEditable(false);
        JOptionPane.showMessageDialog(this, new JScrollPane(area), "Receipt — " + r.billId, JOptionPane.PLAIN_MESSAGE);
    }

    private void applyFilter() {
        String q = txtSearch.getText().trim();
        if (q.isEmpty()) {
            sorter.setRowFilter(null);
        } else {
            sorter.setRowFilter(RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(q)));
        }
    }

    private void refreshTableAndStats() {
        tableModel.setRowCount(0);
        int totalUnits = 0;
        double totalBilled = 0;
        double pending = 0;

        for (BillRecord r : records) {
            tableModel.addRow(new Object[]{
                    r.billId, r.consumerName, r.meterNo, r.category,
                    r.units, String.format("%.2f", r.totalAmount), r.status, r.billingDate
            });
            totalUnits += r.units;
            totalBilled += r.totalAmount;
            if (!"Paid".equalsIgnoreCase(r.status)) {
                pending += r.totalAmount;
            }
        }

        lblKpiBills.setText(String.valueOf(records.size()));
        lblKpiUnits.setText(totalUnits + " u");
        lblKpiRevenue.setText(String.format("₹%.2f", totalBilled));
        lblKpiPending.setText(String.format("₹%.2f", pending));
    }

    private void clearForm() {
        txtName.setText("");
        txtMeter.setText("");
        txtPrev.setText("");
        txtCurr.setText("");
    }

    private void loadSampleData() {
        records.clear();
        records.add(computeBill("Ananya Rao", "MTR-1042", "Domestic", 1200, 1435));
        records.get(0).status = "Paid";
        records.add(computeBill("Sri Lakshmi Bakery", "MTR-8821", "Commercial", 5400, 5910));
        records.add(computeBill("Karthik Nair", "MTR-3190", "Domestic", 810, 895));
        saveToCsv();
        refreshTableAndStats();
    }

    private void saveToCsv() {
        try (PrintWriter out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(DATA_FILE), StandardCharsets.UTF_8))) {
            for (BillRecord r : records) {
                out.println(r.toCsv());
            }
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Failed to save CSV: " + ex.getMessage());
        }
    }

    private void loadFromCsv() {
        File f = new File(DATA_FILE);
        if (!f.exists()) return;
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.trim().isEmpty()) continue;
                BillRecord r = BillRecord.fromCsv(line);
                if (r != null) records.add(r);
            }
        } catch (IOException ignored) {
        }
    }

    private static JPanel createCard() {
        JPanel p = new JPanel();
        p.setBackground(CARD_BG);
        p.setBorder(BorderFactory.createLineBorder(new Color(226, 232, 240)));
        return p;
    }

    private static JButton createFlatButton(String text, Color bg, Color fg) {
        JButton b = new JButton(text);
        b.setBackground(bg);
        b.setForeground(fg);
        b.setFocusPainted(false);
        b.setFont(new Font("SansSerif", Font.BOLD, 12));
        b.setBorder(new EmptyBorder(8, 14, 8, 14));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    private static JLabel fieldLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(new Font("SansSerif", Font.BOLD, 12));
        l.setForeground(TEXT_PRIMARY);
        return l;
    }

    private static JLabel muted(String text) {
        JLabel l = new JLabel(text);
        l.setFont(new Font("SansSerif", Font.PLAIN, 12));
        l.setForeground(TEXT_MUTED);
        return l;
    }

    private static JLabel bold(String text) {
        JLabel l = new JLabel(text);
        l.setFont(new Font("SansSerif", Font.BOLD, 13));
        l.setForeground(TEXT_PRIMARY);
        return l;
    }

    private static JLabel right(JLabel l) {
        l.setHorizontalAlignment(SwingConstants.RIGHT);
        return l;
    }

    private static class StatusRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            String s = value == null ? "" : value.toString();
            setHorizontalAlignment(CENTER);
            setFont(new Font("SansSerif", Font.BOLD, 12));
            if (!isSelected) {
                if ("Paid".equalsIgnoreCase(s)) {
                    c.setForeground(SUCCESS);
                    c.setBackground(new Color(220, 252, 231));
                } else {
                    c.setForeground(DANGER);
                    c.setBackground(new Color(254, 226, 226));
                }
            }
            return c;
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new ElectricityBillingSystem().setVisible(true));
    }
}