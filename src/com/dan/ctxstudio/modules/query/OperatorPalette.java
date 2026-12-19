package com.dan.ctxstudio.modules.query;

import com.dan.ctxstudio.ui.*;
import java.awt.*;
import java.awt.datatransfer.*;
import java.awt.event.*;
import java.awt.geom.RoundRectangle2D;
import java.util.function.Consumer;
import javax.swing.*;

/**
 * Operator-Chips für den CONTAINS-Builder. Klick fügt an der Cursorposition ein,
 * Ziehen per Drag & Drop in den Editor.
 */
public class OperatorPalette extends JPanel {

    /** {Label, Einfügetext, Tooltip}. "|" im Einfügetext markiert die Cursorposition. */
    static final String[][] OPS = {
            {"AND", " AND ", "Beide Begriffe (auch &)"},
            {"OR", " OR ", "Einer der Begriffe (auch |)"},
            {"NOT", " NOT ", "Ausschluss (auch ~)"},
            {"ACCUM", " ACCUM ", "Punkte aufsummieren (auch ,)"},
            {"MINUS", " MINUS ", "Score reduzieren (auch -)"},
            {"NEAR", "NEAR((|, ), 5, TRUE)", "Nähe: Begriffe, Abstand, Reihenfolge"},
            {"Phrase", "{|}", "Exakte Phrase / Escape"},
            {"$Stem", "$|", "Stemming: alle Wortformen"},
            {"?Fuzzy", "?|", "Unscharf (Rechtschreibung)"},
            {"FUZZY()", "FUZZY(|, 60, 100, W)", "FUZZY(term, score, numresults, weight)"},
            {"%Wild", "|%", "Wildcard rechts"},
            {"!Soundex", "!|", "Klangähnlich"},
            {"ABOUT", "ABOUT(|)", "Thematische Suche (Theme-Index)"},
            {"WITHIN", " WITHIN |", "In Section suchen"},
            {"SYN", "SYN(|)", "Thesaurus: Synonyme"},
            {"NT / BT", "NT(|, 1)", "Thesaurus: engere Begriffe"},
            {"Gewicht *", "|*2", "Gewichtung"},
            {"Schwelle >", "(|) > 50", "Nur Treffer über Schwelle"},
            {"Relaxation", "<query><textquery lang=\"GERMAN\" grammar=\"CONTEXT\"><progression>\n"
                    + "  <seq>{|}</seq>\n  <seq>NEAR(({|}), 10)</seq>\n  <seq>$|</seq>\n  <seq>?|</seq>\n"
                    + "</progression></textquery><score datatype=\"INTEGER\" algorithm=\"COUNT\"/></query>",
                    "Progressive Relaxation (Query Template)"},
    };

    public OperatorPalette(Consumer<String> insert) {
        super(new WrapLayout());
        setOpaque(false);
        for (String[] op : OPS) add(new Chip(op[0], op[1], op[2], insert));
    }

    static class Chip extends JComponent {
        private final String label;
        private final String insertText;
        private boolean hover;

        Chip(String label, String insertText, String tip, Consumer<String> insert) {
            this.label = label;
            this.insertText = insertText;
            setToolTipText(tip + " — klicken oder ziehen");
            setFont(FTheme.FONT_SMALL.deriveFont(Font.BOLD));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setTransferHandler(new TransferHandler() {
                @Override public int getSourceActions(JComponent c) { return COPY; }
                @Override protected Transferable createTransferable(JComponent c) {
                    return new StringSelection(insertText.replace("|", ""));
                }
            });
            MouseAdapter ma = new MouseAdapter() {
                private Point press;
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
                @Override public void mousePressed(MouseEvent e) { press = e.getPoint(); }
                @Override public void mouseDragged(MouseEvent e) {
                    if (press != null && press.distance(e.getPoint()) > 5) {
                        getTransferHandler().exportAsDrag(Chip.this, e, TransferHandler.COPY);
                        press = null;
                    }
                }
                @Override public void mouseReleased(MouseEvent e) {
                    if (press != null && contains(e.getPoint())) insert.accept(insertText);
                    press = null;
                }
            };
            addMouseListener(ma);
            addMouseMotionListener(ma);
        }

        @Override public Dimension getPreferredSize() {
            return new Dimension(getFontMetrics(getFont()).stringWidth(label) + 22, 26);
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            FTheme.hints(g2);
            RoundRectangle2D r = new RoundRectangle2D.Float(1, 1, getWidth() - 3, getHeight() - 3, getHeight() - 3, getHeight() - 3);
            g2.setPaint(new GradientPaint(0, 0, FTheme.alpha(FTheme.TEAL, hover ? 90 : 45), getWidth(), 0, FTheme.alpha(FTheme.WINE, hover ? 90 : 45)));
            g2.fill(r);
            g2.setColor(hover ? FTheme.TEAL_LIGHT : FTheme.LINE_STRONG);
            g2.draw(r);
            g2.setFont(getFont());
            FontMetrics fm = g2.getFontMetrics();
            g2.setColor(FTheme.TEXT);
            g2.drawString(label, (getWidth() - fm.stringWidth(label)) / 2, (getHeight() + fm.getAscent() - fm.getDescent()) / 2 - 1);
            g2.dispose();
        }
    }

    /** FlowLayout, das in der Höhe umbricht. */
    static class WrapLayout extends FlowLayout {
        WrapLayout() { super(FlowLayout.LEFT, 6, 6); }

        @Override public Dimension preferredLayoutSize(Container target) { return size(target); }

        @Override public Dimension minimumLayoutSize(Container target) { return size(target); }

        private Dimension size(Container target) {
            synchronized (target.getTreeLock()) {
                int width = target.getWidth() > 0 ? target.getWidth() : 600;
                Insets in = target.getInsets();
                int max = width - in.left - in.right - getHgap() * 2;
                int x = 0, y = getVgap(), rowH = 0;
                for (Component c : target.getComponents()) {
                    Dimension d = c.getPreferredSize();
                    if (x > 0 && x + d.width > max) { y += rowH + getVgap(); x = 0; rowH = 0; }
                    x += d.width + getHgap();
                    rowH = Math.max(rowH, d.height);
                }
                return new Dimension(width, y + rowH + getVgap() + in.top + in.bottom);
            }
        }
    }
}
