package com.dan.ctxstudio.ui;

import java.awt.*;
import java.util.*;
import java.util.regex.*;
import javax.swing.*;
import javax.swing.event.*;
import javax.swing.text.*;

/**
 * SQL/PLSQL-Editor mit Syntax-Highlighting (Keywords, CTX-Pakete, Strings, Kommentare, Zahlen)
 * und Zeilennummern-Leiste. Über {@link #wrap()} in eine FScrollPane packen.
 */
public class FCodeEditor extends JTextPane {

    private static final Set<String> KEYWORDS = new HashSet<>(Arrays.asList((
            "SELECT FROM WHERE AND OR NOT IN IS NULL AS ON JOIN LEFT RIGHT INNER OUTER FULL CROSS GROUP BY ORDER HAVING "
          + "UNION ALL MINUS INTERSECT DISTINCT INSERT INTO VALUES UPDATE SET DELETE MERGE USING WHEN MATCHED THEN ELSE END "
          + "CASE CREATE ALTER DROP TABLE INDEX VIEW SEQUENCE SYNONYM GRANT REVOKE TRUNCATE COMMIT ROLLBACK SAVEPOINT "
          + "BEGIN DECLARE EXCEPTION LOOP FOR WHILE IF ELSIF RETURN FUNCTION PROCEDURE PACKAGE BODY REPLACE TYPE "
          + "INDEXTYPE PARAMETERS REBUILD ONLINE PARALLEL NOPARALLEL ASC DESC LIKE BETWEEN EXISTS ROWNUM ROWID "
          + "FETCH FIRST NEXT ROWS ONLY OFFSET WITH CONNECT PRIOR START LEVEL DUAL VARCHAR2 NUMBER CLOB BLOB DATE "
          + "PRIMARY KEY FOREIGN REFERENCES CONSTRAINT UNIQUE DEFAULT CHECK EXECUTE IMMEDIATE OUT NOCOPY TRUE FALSE "
          + "CONTAINS SCORE CATSEARCH MATCHES MATCH_SCORE").split(" ")));

    private static final Pattern CTX = Pattern.compile("(?i)\\b(CTX_[A-Z_]+|CTXSYS|DBMS_[A-Z_]+)\\b");
    private static final Pattern WORD = Pattern.compile("\\b[A-Za-z_][A-Za-z0-9_$#]*\\b");
    private static final Pattern NUMBER = Pattern.compile("\\b\\d+(\\.\\d+)?\\b");
    private static final Pattern STRING = Pattern.compile("'(?:[^']|'')*'?");
    private static final Pattern COMMENT = Pattern.compile("--[^\\n]*|/\\*(?s:.*?)(\\*/|$)");

    private final SimpleAttributeSet sPlain = attr(FTheme.TEXT, false);
    private final SimpleAttributeSet sKey = attr(FTheme.SYN_KEYWORD, true);
    private final SimpleAttributeSet sCtx = attr(FTheme.SYN_CTX, true);
    private final SimpleAttributeSet sStr = attr(FTheme.SYN_STRING, false);
    private final SimpleAttributeSet sNum = attr(FTheme.SYN_NUMBER, false);
    private final SimpleAttributeSet sCom = attr(FTheme.SYN_COMMENT, false);
    private boolean highlighting;

    public FCodeEditor() {
        setBackground(new Color(0x0B0F14));
        setForeground(FTheme.TEXT);
        setCaretColor(FTheme.TEAL_LIGHT);
        setSelectionColor(FTheme.alpha(FTheme.TEAL, 110));
        setSelectedTextColor(Color.WHITE);
        setFont(FTheme.FONT_MONO);
        setMargin(new Insets(6, 8, 6, 8));
        getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { schedule(); }
            @Override public void removeUpdate(DocumentEvent e) { schedule(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        });
    }

    private static SimpleAttributeSet attr(Color c, boolean bold) {
        SimpleAttributeSet a = new SimpleAttributeSet();
        StyleConstants.setForeground(a, c);
        StyleConstants.setBold(a, bold);
        return a;
    }

    private void schedule() {
        if (!highlighting) SwingUtilities.invokeLater(this::highlight);
    }

    /** Volltext-Neueinfärbung (für Konsolen-Größen ausreichend schnell). */
    public void highlight() {
        if (highlighting) return;
        highlighting = true;
        try {
            StyledDocument doc = getStyledDocument();
            String text = doc.getText(0, doc.getLength());
            doc.setCharacterAttributes(0, text.length(), sPlain, true);
            Matcher m = WORD.matcher(text);
            while (m.find()) {
                if (KEYWORDS.contains(m.group().toUpperCase())) {
                    doc.setCharacterAttributes(m.start(), m.end() - m.start(), sKey, true);
                }
            }
            apply(doc, CTX.matcher(text), sCtx);
            apply(doc, NUMBER.matcher(text), sNum);
            apply(doc, STRING.matcher(text), sStr);
            apply(doc, COMMENT.matcher(text), sCom);
        } catch (BadLocationException ignored) {
            // nicht erwartet
        } finally {
            highlighting = false;
        }
    }

    private static void apply(StyledDocument doc, Matcher m, AttributeSet a) {
        while (m.find()) doc.setCharacterAttributes(m.start(), m.end() - m.start(), a, true);
    }

    @Override
    public void setText(String t) {
        super.setText(t);
        highlight();
    }

    /** Text der Auswahl oder — ohne Auswahl — des Statements unter dem Cursor (durch Leerzeilen/; getrennt). */
    public String getStatementAtCaret() {
        String sel = getSelectedText();
        if (sel != null && !sel.trim().isEmpty()) return sel.trim();
        String all = getText().replace("\r", "");
        int caret = Math.min(getCaretPosition(), all.length());
        int start = all.lastIndexOf("\n\n", Math.max(0, caret - 1));
        start = start < 0 ? 0 : start + 2;
        int end = all.indexOf("\n\n", caret);
        end = end < 0 ? all.length() : end;
        String stmt = all.substring(start, end).trim();
        return stmt.isEmpty() ? all.trim() : stmt;
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        Component p = getParent();
        return p == null || getUI().getPreferredSize(this).width <= p.getSize().width;
    }

    /**
     * Wer waagerecht scrollt, bekommt die volle Breite seiner längsten Zeile. JEditorPane nähme in einem sehr schmalen
     * Bereich (schmaler als das längste Wort) nur die Mindestbreite und bräche die Zeilen trotz Rollbalken um.
     */
    @Override
    public Dimension getPreferredSize() {
        if (!(getParent() instanceof JViewport) || getScrollableTracksViewportWidth()) return super.getPreferredSize();
        Insets i = getInsets();
        int width = getUI().getPreferredSize(this).width;
        View root = getUI().getRootView(this);
        root.setSize(width - i.left - i.right, Short.MAX_VALUE); // die Höhe gilt für Zeilen ohne Umbruch
        return new Dimension(width, (int) Math.ceil(root.getPreferredSpan(View.Y_AXIS)) + i.top + i.bottom);
    }

    public FScrollPane wrap() {
        FScrollPane sp = new FScrollPane(this);
        sp.setRowHeaderView(new LineGutter(this));
        return sp;
    }

    /** Zeilennummern-Leiste. */
    static class LineGutter extends JComponent {
        private final JTextComponent editor;

        LineGutter(JTextComponent editor) {
            this.editor = editor;
            setFont(FTheme.FONT_MONO.deriveFont(11f));
            editor.getDocument().addDocumentListener(new DocumentListener() {
                @Override public void insertUpdate(DocumentEvent e) { revalidate(); repaint(); }
                @Override public void removeUpdate(DocumentEvent e) { revalidate(); repaint(); }
                @Override public void changedUpdate(DocumentEvent e) { }
            });
            editor.addCaretListener(e -> repaint());
        }

        @Override
        public Dimension getPreferredSize() {
            int lines = editor.getDocument().getDefaultRootElement().getElementCount();
            int digits = Math.max(3, String.valueOf(lines).length());
            return new Dimension(14 + digits * getFontMetrics(getFont()).charWidth('0'), editor.getPreferredSize().height);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            FTheme.hints(g2);
            g2.setColor(new Color(0x0E141B));
            g2.fillRect(0, 0, getWidth(), getHeight());
            g2.setColor(FTheme.LINE);
            g2.fillRect(getWidth() - 1, 0, 1, getHeight());
            g2.setFont(getFont());
            FontMetrics fm = g2.getFontMetrics();
            Element root = editor.getDocument().getDefaultRootElement();
            int caretLine = root.getElementIndex(editor.getCaretPosition());
            Rectangle clip = g.getClipBounds();
            for (int i = 0; i < root.getElementCount(); i++) {
                try {
                    @SuppressWarnings("deprecation")
                    Rectangle r = editor.modelToView(root.getElement(i).getStartOffset());
                    if (r == null) continue;
                    if (r.y + r.height < clip.y) continue;
                    if (r.y > clip.y + clip.height) break;
                    String s = String.valueOf(i + 1);
                    g2.setColor(i == caretLine ? FTheme.TEAL_LIGHT : FTheme.TEXT_MUTED);
                    g2.drawString(s, getWidth() - 7 - fm.stringWidth(s), r.y + fm.getAscent());
                } catch (BadLocationException ignored) {
                    // überspringen
                }
            }
            g2.dispose();
        }
    }
}
