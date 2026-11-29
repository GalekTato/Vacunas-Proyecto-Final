package mx.edu.vacunas.client.gui.ui.components;

import mx.edu.vacunas.client.gui.theme.ThemeManager;
import mx.edu.vacunas.common.parser.NombreFormato;
import mx.edu.vacunas.common.theme.CatppuccinPalette;
import mx.edu.vacunas.common.theme.ThemeMode;

import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.*;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Popup desplegable de sugerencias en vivo (Catppuccin Mocha/Latte) para JTextField.
 * Coincide sin comas ni acentos y no roba el foco de escritura.
 */
public final class AutoSuggestSupport {

    private static final int MAX_ITEMS = 8;

    private AutoSuggestSupport() {
    }

    public static void install(
            JTextField field,
            Supplier<List<String>> suggestionsSupplier,
            Consumer<String> onAccepted) {

        DefaultListModel<String> model = new DefaultListModel<>();
        JList<String> list = new JList<>(model);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFocusable(false);
        list.setFont(ThemeManager.uiFont().deriveFont(13f));
        list.setFixedCellHeight(28);
        list.setBorder(new EmptyBorder(2, 6, 2, 6));

        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);

        JPopupMenu popup = new JPopupMenu();
        popup.setFocusable(false);
        popup.setRequestFocusEnabled(false);
        popup.setLayout(new BorderLayout());
        popup.add(scroll, BorderLayout.CENTER);

        Runnable applyPalette = () -> {
            CatppuccinPalette p = ThemeManager.palette();
            ThemeMode mode = ThemeManager.currentMode();
            list.setBackground(ThemeManager.color(p.surface0()));
            list.setForeground(ThemeManager.color(p.text()));
            list.setSelectionBackground(ThemeManager.color(p.sapphire()));
            list.setSelectionForeground(ThemeManager.color(mode == ThemeMode.LATTE ? p.base() : p.crust()));
            popup.setBackground(ThemeManager.color(p.surface0()));
            popup.setBorder(new CompoundBorder(
                    new LineBorder(ThemeManager.color(p.sapphire()), 1),
                    new EmptyBorder(2, 2, 2, 2)));
        };
        applyPalette.run();
        ThemeManager.addListener((m, p) -> applyPalette.run());

        boolean[] suppressDoc = {false};

        Runnable acceptSelected = () -> {
            String selected = list.getSelectedValue();
            if (selected == null) {
                return;
            }
            suppressDoc[0] = true;
            try {
                field.setText(selected);
                field.setCaretPosition(selected.length());
            } finally {
                suppressDoc[0] = false;
            }
            popup.setVisible(false);
            if (onAccepted != null) {
                onAccepted.accept(selected);
            }
        };

        Runnable refreshPopup = () -> {
            if (!field.isShowing() || !field.isFocusOwner()) {
                popup.setVisible(false);
                return;
            }
            String query = field.getText();
            List<String> all = suggestionsSupplier.get();
            if (all == null || all.isEmpty()) {
                popup.setVisible(false);
                return;
            }
            List<String> ranked = all.stream()
                    .map(item -> new RankedItem(item, NombreFormato.rankMatch(item, query)))
                    .filter(r -> r.rank >= 0)
                    .sorted(Comparator.comparingInt((RankedItem r) -> r.rank)
                            .thenComparing(r -> r.text, String.CASE_INSENSITIVE_ORDER))
                    .limit(MAX_ITEMS)
                    .map(r -> r.text)
                    .toList();

            if (ranked.isEmpty() || (ranked.size() == 1 && ranked.getFirst().equalsIgnoreCase(query.trim()))) {
                popup.setVisible(false);
                return;
            }

            model.clear();
            for (String s : ranked) {
                model.addElement(s);
            }
            list.setSelectedIndex(0);
            int visibleRows = Math.min(ranked.size(), 6);
            list.setVisibleRowCount(visibleRows);
            int width = Math.max(field.getWidth(), 240);
            int height = visibleRows * 28 + 8;
            scroll.setPreferredSize(new Dimension(width, height));
            popup.pack();
            popup.show(field, 0, field.getHeight() + 2);
        };

        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                if (!suppressDoc[0]) {
                    SwingUtilities.invokeLater(refreshPopup);
                }
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                if (!suppressDoc[0]) {
                    if (field.getText().isBlank()) {
                        popup.setVisible(false);
                    } else {
                        SwingUtilities.invokeLater(refreshPopup);
                    }
                }
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
            }
        });

        field.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_DOWN) {
                    if (!popup.isVisible()) {
                        refreshPopup.run();
                    } else if (model.getSize() > 0) {
                        int next = Math.min(list.getSelectedIndex() + 1, model.getSize() - 1);
                        list.setSelectedIndex(next);
                        list.ensureIndexIsVisible(next);
                    }
                    e.consume();
                } else if (e.getKeyCode() == KeyEvent.VK_UP && popup.isVisible()) {
                    int prev = Math.max(list.getSelectedIndex() - 1, 0);
                    list.setSelectedIndex(prev);
                    list.ensureIndexIsVisible(prev);
                    e.consume();
                } else if (e.getKeyCode() == KeyEvent.VK_ENTER && popup.isVisible() && list.getSelectedIndex() >= 0) {
                    acceptSelected.run();
                    e.consume();
                } else if (e.getKeyCode() == KeyEvent.VK_ESCAPE && popup.isVisible()) {
                    popup.setVisible(false);
                    e.consume();
                }
            }
        });

        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                SwingUtilities.invokeLater(() -> popup.setVisible(false));
            }
        });

        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                int idx = list.locationToIndex(e.getPoint());
                if (idx >= 0) {
                    list.setSelectedIndex(idx);
                    acceptSelected.run();
                }
            }
        });
    }

    private record RankedItem(String text, int rank) {
    }
}
