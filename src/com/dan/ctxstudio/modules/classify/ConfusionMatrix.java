package com.dan.ctxstudio.modules.classify;

import com.dan.ctxstudio.model.EvalReport;
import com.dan.ctxstudio.ui.FTheme;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import javax.swing.*;

/**
 * Verwechslungsmatrix: Zeilen = Soll-Kategorie, Spalten = vorhergesagte Kategorie plus „keine“. Diagonale türkis,
 * Verwechslungen magenta, Deckkraft nach Anteil an der Zeile. Klick auf eine Zelle wählt das Paar (Soll, Ist).
 */
public final class ConfusionMatrix extends JComponent {

    public interface Listener {
        void cellSelected(Long actual, Long predicted, boolean any);
    }

    private EvalReport report;
    private Function<Long, String> names = String::valueOf;
    private final List<Long> rows = new ArrayList<>();
    private final List<Long> colsList = new ArrayList<>();
    private int selR = -1, selC = -1, hoverR = -1, hoverC = -1;
    private Listener listener;
    private int left, top, cell, colW;
    private boolean nameColumns;
    private String noneHeader = "keine", noneTip = "keine Regel griff";

    public ConfusionMatrix() {
        setOpaque(false);
        setPreferredSize(new Dimension(320, 260));
        ToolTipManager.sharedInstance().registerComponent(this);
        MouseAdapter m = new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent e) {
                int[] rc = at(e.getPoint());
                if (rc[0] != hoverR || rc[1] != hoverC) {
                    hoverR = rc[0];
                    hoverC = rc[1];
                    repaint();
                }
            }

            @Override public void mouseExited(MouseEvent e) {
                hoverR = hoverC = -1;
                repaint();
            }

            @Override public void mouseClicked(MouseEvent e) {
                int[] rc = at(e.getPoint());
                if (rc[0] < 0 || (rc[0] == selR && rc[1] == selC)) {
                    selR = selC = -1;
                    if (listener != null) listener.cellSelected(null, null, true);
                } else {
                    selR = rc[0];
                    selC = rc[1];
                    if (listener != null) listener.cellSelected(rows.get(selR), colsList.get(selC), false);
                }
                repaint();
            }
        };
        addMouseListener(m);
        addMouseMotionListener(m);
    }

    public void setListener(Listener l) { listener = l; }

    /** Spaltenköpfe mit Namen statt Nummern (bei wenigen, kurzen Kategorien). */
    public void setNameColumns(boolean on) {
        nameColumns = on;
        repaint();
    }

    /** Spalte für „nichts erkannt“: Kopf (null = Spalte weglassen, wenn sie leer ist) und Tooltip. */
    public void setNone(String header, String tip) {
        noneHeader = header;
        noneTip = tip;
    }

    public void setReport(EvalReport r, Function<Long, String> names) {
        this.report = r;
        this.names = names;
        rows.clear();
        colsList.clear();
        selR = selC = -1;
        if (r != null) {
            rows.addAll(r.categories);
            colsList.addAll(r.categories);
            boolean anyNone = false;
            for (Long a : r.categories) if (r.count(a, null) > 0) anyNone = true;
            if (noneHeader != null || anyNone) colsList.add(null);
        }
        repaint();
    }

    private int[] at(Point p) {
        if (report == null || cell <= 0 || colW <= 0) return new int[]{-1, -1};
        int c = (p.x - left) / colW, r = (p.y - top) / cell;
        if (p.x < left || p.y < top || r >= rows.size() || c >= colsList.size()) return new int[]{-1, -1};
        return new int[]{r, c};
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        int[] rc = at(e.getPoint());
        if (rc[0] < 0) return null;
        Long a = rows.get(rc[0]), p = colsList.get(rc[1]);
        int n = report.count(a, p);
        return "<html>Soll <b>" + names.apply(a) + "</b><br>" + (p == null ? noneTip : "erkannt als <b>" + names.apply(p) + "</b>")
                + "<br>" + n + " Dokument" + (n == 1 ? "" : "e") + "</html>";
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        FTheme.hints(g2);
        if (report == null || rows.isEmpty()) {
            g2.setColor(FTheme.TEXT_MUTED);
            g2.setFont(FTheme.FONT_SMALL);
            g2.drawString("Noch keine Auswertung.", 12, 24);
            g2.dispose();
            return;
        }
        g2.setFont(FTheme.FONT_SMALL);
        FontMetrics fm = g2.getFontMetrics();
        int labelW = 0;
        for (Long r : rows) labelW = Math.max(labelW, fm.stringWidth(shortName(r)));
        labelW = Math.min(labelW, 150);
        left = labelW + 14;
        top = 34;
        cell = Math.max(18, Math.min(52, Math.min((getWidth() - left - 6) / colsList.size(), (getHeight() - top - 18) / Math.max(1, rows.size()))));
        colW = cell;
        if (nameColumns) {
            // Namen als Spaltenköpfe: Spalte so breit wie der längste Kopf, solange die Breite reicht
            int headW = 0;
            for (Long p : colsList) headW = Math.max(headW, fm.stringWidth(header(p)));
            colW = Math.max(cell, Math.min(headW + 10, (getWidth() - left - 6) / colsList.size()));
        }
        // Kopf
        g2.setColor(FTheme.TEXT_DIM);
        g2.drawString("erkannt als →", left, 12);
        for (int c = 0; c < colsList.size(); c++) {
            Long p = colsList.get(c);
            String s = header(p);
            int x = left + c * colW + (colW - fm.stringWidth(s)) / 2;
            g2.setColor(c == hoverC ? FTheme.TEAL_LIGHT : FTheme.TEXT_DIM);
            g2.drawString(s, x, top - 6);
        }
        for (int r = 0; r < rows.size(); r++) {
            Long a = rows.get(r);
            int total = 0;
            for (Long p : colsList) total += report.count(a, p);
            String s = shortName(a);
            while (fm.stringWidth(s) > labelW && s.length() > 3) s = s.substring(0, s.length() - 2) + "…";
            g2.setColor(r == hoverR ? FTheme.TEAL_LIGHT : FTheme.TEXT_DIM);
            g2.drawString(s, left - 8 - fm.stringWidth(s), top + r * cell + (cell + fm.getAscent() - fm.getDescent()) / 2);
            for (int c = 0; c < colsList.size(); c++) {
                Long p = colsList.get(c);
                int n = report.count(a, p);
                float share = total == 0 ? 0 : (float) n / total;
                RoundRectangle2D rr = new RoundRectangle2D.Float(left + c * colW + 2, top + r * cell + 2, colW - 4, cell - 4, 8, 8);
                boolean diag = a.equals(p);
                Color base = diag ? FTheme.TEAL : p == null ? FTheme.WARN : FTheme.MAGENTA;
                g2.setColor(FTheme.PANEL_2);
                g2.fill(rr);
                if (n > 0) {
                    g2.setColor(FTheme.alpha(base, (int) (50 + 190 * share)));
                    g2.fill(rr);
                }
                g2.setColor(r == selR && c == selC ? Color.WHITE : (r == hoverR && c == hoverC ? FTheme.LINE_STRONG : FTheme.LINE));
                g2.draw(rr);
                if (n > 0) {
                    String t = String.valueOf(n);
                    g2.setColor(share > 0.45 ? Color.WHITE : FTheme.TEXT);
                    g2.setFont(FTheme.FONT_SMALL.deriveFont(Font.BOLD));
                    FontMetrics bm = g2.getFontMetrics();
                    g2.drawString(t, left + c * colW + (colW - bm.stringWidth(t)) / 2, top + r * cell + (cell + bm.getAscent() - bm.getDescent()) / 2);
                    g2.setFont(FTheme.FONT_SMALL);
                }
            }
        }
        g2.setColor(FTheme.TEXT_MUTED);
        g2.drawString("↑ Soll-Kategorie", 4, top + rows.size() * cell + 14);
        g2.dispose();
    }

    private String header(Long p) {
        return p == null ? (noneHeader == null ? "–" : noneHeader) : nameColumns ? shortName(p) : String.valueOf(p);
    }

    private String shortName(Long id) {
        return names.apply(id);
    }
}
