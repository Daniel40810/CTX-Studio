package com.dan.ctxstudio.app;

import com.dan.ctxstudio.dal.SqlLog;
import com.dan.ctxstudio.modules.classify.ClassifyModule;
import com.dan.ctxstudio.modules.console.SqlConsoleModule;
import com.dan.ctxstudio.modules.dash.DashboardModule;
import com.dan.ctxstudio.modules.text.TextAnalysisModule;
import com.dan.ctxstudio.modules.docs.DocumentsModule;
import com.dan.ctxstudio.modules.home.HomeModule;
import com.dan.ctxstudio.modules.index.IndexManagerModule;
import com.dan.ctxstudio.modules.prefs.PreferencesModule;
import com.dan.ctxstudio.modules.query.QueryLabModule;
import com.dan.ctxstudio.modules.thes.ThesaurusModule;
import com.dan.ctxstudio.ui.FTheme;
import java.awt.*;
import javax.swing.*;

/** Einstiegspunkt: CTX Studio Deluxe. */
public final class CtxStudio {

    private CtxStudio() { }

    public static void main(String[] args) {
        Thread.setDefaultUncaughtExceptionHandler((th, ex) ->
                SqlLog.error("Unbehandelter Fehler in " + th.getName() + ": " + ex, ex));
        System.setProperty("awt.useSystemAAFontSettings", "lcd");
        System.setProperty("swing.aatext", "true");
        SwingUtilities.invokeLater(() -> {
            installDefaults();
            MainFrame f = new MainFrame();
            registerModules(f);
            java.io.File lf = SqlLog.getLogFile();
            SqlLog.info("Protokolldatei: " + (lf == null ? "nicht beschreibbar – nur Panel" : lf.getPath()));
            f.show("home");
            f.setExtendedState(f.getExtendedState() | Frame.MAXIMIZED_BOTH);
            f.setVisible(true);
        });
    }

    public static void registerModules(MainFrame f) {
        HomeModule home = new HomeModule(f::show);
        f.addModule(home);
        f.addSection("Indizierung");
        IndexManagerModule indexModule = new IndexManagerModule();
        f.addModule(indexModule);
        f.addModule(new PreferencesModule(f::show, indexModule));
        f.addSection("Suche");
        QueryLabModule queryLab = new QueryLabModule();
        f.addModule(queryLab);
        DocumentsModule docs = new DocumentsModule();
        f.addModule(docs);
        DocumentOpener opener = docs.opener(f::show);
        queryLab.setDocumentOpener(opener);
        indexModule.setDocumentOpener(opener);
        docs.setQueryOpener((index, q) -> {
            f.show("query");
            queryLab.openQuery(index, q);
        });
        ThesaurusModule thes = new ThesaurusModule();
        thes.setQueryOpener((index, q) -> {
            f.show("query");
            queryLab.openQuery(index, q);
        });
        f.addModule(thes);
        f.addSection("Analyse");
        ClassifyModule classify = new ClassifyModule();
        classify.setDocumentOpener(opener);
        classify.setQueryOpener((index, q) -> {
            f.show("query");
            queryLab.openQuery(index, q);
        });
        f.addModule(classify);
        TextAnalysisModule text = new TextAnalysisModule();
        text.setDocumentOpener(opener);
        f.addModule(text);
        DashboardModule dash = new DashboardModule();
        dash.setIndexOpener((name, tab) -> {
            indexModule.openIndex(name, tab);
            f.show("index");
        });
        dash.setOptimizeOpener(name -> {
            indexModule.optimizeIndex(name);
            f.show("index");
        });
        f.addModule(dash);
        f.addSection("Werkzeuge");
        f.addModule(new SqlConsoleModule());
    }

    public static void installDefaults() {
        UIManager.put("ToolTip.background", FTheme.PANEL_3);
        UIManager.put("ToolTip.foreground", FTheme.TEXT);
        UIManager.put("ToolTip.border", BorderFactory.createLineBorder(FTheme.LINE_STRONG));
        UIManager.put("ToolTip.font", FTheme.FONT_SMALL);
        UIManager.put("Panel.background", FTheme.BG);
        UIManager.put("OptionPane.background", FTheme.BG);
        UIManager.put("Tree.background", FTheme.PANEL);
        UIManager.put("Tree.textForeground", FTheme.TEXT);
        UIManager.put("Tree.textBackground", FTheme.PANEL);
        UIManager.put("Tree.selectionBackground", FTheme.alpha(FTheme.TEAL, 120));
        UIManager.put("Tree.selectionForeground", Color.WHITE);
        UIManager.put("Tree.selectionBorderColor", FTheme.TEAL);
        UIManager.put("TextPane.background", FTheme.PANEL);
        UIManager.put("EditorPane.background", FTheme.PANEL);
        UIManager.put("PopupMenu.background", FTheme.PANEL_2);
        UIManager.put("PopupMenu.border", BorderFactory.createLineBorder(FTheme.LINE_STRONG));
        UIManager.put("MenuItem.background", FTheme.PANEL_2);
        UIManager.put("MenuItem.foreground", FTheme.TEXT);
        UIManager.put("MenuItem.selectionBackground", FTheme.alpha(FTheme.TEAL, 140));
        UIManager.put("MenuItem.selectionForeground", Color.WHITE);
        UIManager.put("MenuItem.font", FTheme.FONT);
        UIManager.put("Spinner.background", FTheme.PANEL);
        UIManager.put("FileChooser.readOnly", Boolean.FALSE);
    }
}
