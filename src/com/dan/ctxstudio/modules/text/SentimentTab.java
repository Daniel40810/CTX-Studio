package com.dan.ctxstudio.modules.text;

import com.dan.ctxstudio.app.DocumentOpener;
import com.dan.ctxstudio.dal.CtxClassifyDao;
import com.dan.ctxstudio.model.SentimentClassifier;
import java.awt.BorderLayout;
import java.util.List;
import java.util.Map;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;

/** Gemeinsame Basis der Sentiment-Reiter (Labels, Training, Auswertung, Test). */
abstract class SentimentTab extends JPanel {

    interface Host {
        /** Gewählter Klassifizierer (Standard oder trainiert), null = keiner. */
        SentimentClassifier classifier();
        List<SentimentClassifier> classifiers();
        List<CtxClassifyDao.Source> sources();
        /** Lexer je Index (AUTO_LEXER, BASIC_LEXER …). */
        Map<String, String> lexers();
        DocumentOpener opener();
        SentimentSettings settings();
        void scriptChanged();
        /** Klassifizierer neu laden und einen auswählen (Name, null = Auswahl behalten). */
        void reloadClassifiers(String select, Runnable after);
        /** Anderen Sentiment-Reiter zeigen. */
        void showTab(SentimentTab tab);
        /** Sentiment-Reiter nach Titel (Labels, Training, Auswertung, Test). */
        SentimentTab tab(String title);
    }

    protected final Host host;

    SentimentTab(Host host) {
        super(new BorderLayout(0, 8));
        this.host = host;
        setOpaque(false);
        setBorder(new EmptyBorder(10, 4, 4, 4));
    }

    abstract String title();

    abstract String script();

    String scriptHint() { return " "; }

    /** Anderer Klassifizierer gewählt. */
    void classifierChanged() { }

    /** Quellen bzw. Lexer neu geladen. */
    void sourcesChanged() { }

    /** Reiter wird sichtbar. */
    void shown() { }

    boolean autoLexer(CtxClassifyDao.Source s) {
        return s != null && "AUTO_LEXER".equals(host.lexers().get(s.index));
    }
}
