package com.stayawake.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;

import com.stayawake.i18n.LangManager;
import com.stayawake.service.ProcessInfo;
import com.stayawake.service.ProcessMonitorService;

import io.reactivex.rxjava3.schedulers.Schedulers;

public final class ProcessPickerDialog extends JDialog {
	private final ProcessMonitorService processMonitorService;
	private final LangManager lang;
	private final DefaultTableModel tableModel;
	private final JTable table;
	private final JTextField searchField;
	private final JButton refreshBtn;

	private List<ProcessInfo> allProcesses = List.of();
	private ProcessInfo selectedProcess;

	private ProcessPickerDialog(Frame owner, ProcessMonitorService processMonitorService, LangManager lang) {
		super(owner, lang.get("dialog.process.title"), true);
		this.processMonitorService = processMonitorService;
		this.lang = lang;

		this.tableModel = new DefaultTableModel(new Object[] { lang.get("dialog.process.col.pid"),
				lang.get("dialog.process.col.name"), lang.get("dialog.process.col.command") }, 0) {
			@Override
			public boolean isCellEditable(int row, int column) {
				return false;
			}

			@Override
			public Class<?> getColumnClass(int columnIndex) {
				return columnIndex == 0 ? Long.class : String.class;
			}
		};

		this.table = new JTable(tableModel);
		this.table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		this.table.setAutoCreateRowSorter(true);
		this.table.getColumnModel().getColumn(0).setPreferredWidth(80);
		this.table.getColumnModel().getColumn(1).setPreferredWidth(180);
		this.table.getColumnModel().getColumn(2).setPreferredWidth(340);

		this.table.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseClicked(MouseEvent e) {
				if (e.getClickCount() == 2 && table.getSelectedRow() >= 0) {
					confirmSelection();
				}
			}
		});

		this.searchField = new JTextField(20);
		this.searchField.getDocument().addDocumentListener(new DocumentListener() {
			@Override
			public void insertUpdate(DocumentEvent e) {
				applyFilter();
			}

			@Override
			public void removeUpdate(DocumentEvent e) {
				applyFilter();
			}

			@Override
			public void changedUpdate(DocumentEvent e) {
				applyFilter();
			}
		});

		this.refreshBtn = new JButton(lang.get("dialog.process.refresh"));
		this.refreshBtn.addActionListener(e -> reloadProcessesAsync());

		JPanel topPanel = new JPanel(new BorderLayout(8, 0));
		topPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 6, 10));
		topPanel.add(new JLabel(lang.get("dialog.process.search")), BorderLayout.WEST);
		topPanel.add(searchField, BorderLayout.CENTER);
		topPanel.add(refreshBtn, BorderLayout.EAST);

		JButton selectBtn = new JButton(lang.get("dialog.process.select"));
		selectBtn.addActionListener(e -> confirmSelection());

		JButton cancelBtn = new JButton(lang.get("dialog.process.cancel"));
		cancelBtn.addActionListener(e -> {
			selectedProcess = null;
			dispose();
		});

		JPanel bottomPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
		bottomPanel.add(cancelBtn);
		bottomPanel.add(selectBtn);

		JScrollPane scrollPane = new JScrollPane(table);
		scrollPane.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));

		setLayout(new BorderLayout());
		add(topPanel, BorderLayout.NORTH);
		add(scrollPane, BorderLayout.CENTER);
		add(bottomPanel, BorderLayout.SOUTH);

		getRootPane().setDefaultButton(selectBtn);
		getRootPane().registerKeyboardAction(e -> {
			selectedProcess = null;
			dispose();
		}, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);

		setPreferredSize(new Dimension(640, 420));
		pack();
		setLocationRelativeTo(owner);

		reloadProcessesAsync();
	}

	public static Optional<ProcessInfo> showPicker(Frame owner, ProcessMonitorService service, LangManager lang) {
		ProcessPickerDialog dialog = new ProcessPickerDialog(owner, service, lang);
		dialog.setVisible(true);
		return Optional.ofNullable(dialog.selectedProcess);
	}

	private void reloadProcessesAsync() {
		refreshBtn.setEnabled(false);
		CompletableFuture.supplyAsync(processMonitorService::listRunningProcesses, Schedulers.io()::scheduleDirect)
				.whenComplete((processes, err) -> SwingUtilities.invokeLater(() -> {
					refreshBtn.setEnabled(true);
					if (err == null && processes != null && isDisplayable()) {
						allProcesses = processes;
						applyFilter();
					}
				}));
	}

	private void applyFilter() {
		String query = searchField.getText().trim().toLowerCase(Locale.ROOT);
		tableModel.setRowCount(0);
		for (ProcessInfo info : allProcesses) {
			if (query.isEmpty() || info.name().toLowerCase(Locale.ROOT).contains(query)
					|| String.valueOf(info.pid()).contains(query)
					|| info.commandPath().toLowerCase(Locale.ROOT).contains(query)) {
				tableModel.addRow(new Object[] { info.pid(), info.name(), info.commandPath() });
			}
		}
	}

	private void confirmSelection() {
		int viewRow = table.getSelectedRow();
		if (viewRow < 0) {
			JOptionPane.showMessageDialog(this, lang.get("dialog.process.none_selected"),
					lang.get("dialog.process.title"), JOptionPane.WARNING_MESSAGE);
			return;
		}
		int modelRow = table.convertRowIndexToModel(viewRow);
		long pid = (Long) tableModel.getValueAt(modelRow, 0);
		selectedProcess = allProcesses.stream().filter(p -> p.pid() == pid).findFirst()
				.orElseGet(() -> new ProcessInfo(pid, (String) tableModel.getValueAt(modelRow, 1),
						(String) tableModel.getValueAt(modelRow, 2), null));
		dispose();
	}
}