package com.dan.ctxstudio.film;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;

import com.dan.ctxstudio.dal.CtxAnalysisDao;
import com.dan.ctxstudio.dal.CtxClassifyDao;
import com.dan.ctxstudio.dal.CtxClassifyDao.Source;
import com.dan.ctxstudio.dal.CtxSentimentDao;
import com.dan.ctxstudio.dal.CtxSentimentTrainDao;
import com.dan.ctxstudio.dal.CtxSentimentTrainDao.LabelSource;
import com.dan.ctxstudio.dal.CtxSession;
import com.dan.ctxstudio.dal.Jdbc;
import com.dan.ctxstudio.dal.SqlRunner;
import com.dan.ctxstudio.film.Mitschnitt.Abschnitt;
import com.dan.ctxstudio.model.ClusterSet;
import com.dan.ctxstudio.model.RuleIndex;
import com.dan.ctxstudio.model.SentimentClassifier;
import com.dan.ctxstudio.model.SqlResult;
import com.dan.ctxstudio.modules.console.SqlConsoleModule;

/**
 * Was die Folgen E08 „Klassifikation“, E09 „Textanalyse“ und E10 „SQL-Konsole“ über den ersten Mitschnitt hinaus brauchen.
 *
 * <p>Auch dieser Teil liest nur. Er trainiert nicht, clustert nicht und legt keine Policy an, denn all das schreibt in die
 * Datenbank. Beim Bewerten der Stimmung stellt das Programm die Sprache der Sitzung kurz um und wieder zurück.</p>
 */
final class MitschnittStaffel3 {

    /** Der Volltextindex, dessen Meldungen eine Kategorie haben; er dient auch als Policy für das Markup. */
    private static final String MELDUNGEN = "MELDUNG_IX";
    private static final List<String> KLASSIFIKATOREN = List.of("KLASSE_REGEL_IX", "KLASSE_SVM_IX");

    /** Texte für MATCHES: je Kategorie einer, dazu einer, den zwei Kategorien treffen könnten, und einer ohne passende Regel. */
    private static final String[] MELDETEXTE = {
        "Der Wetterdienst erwartet Sturmböen aus Südwest, der Wind legt am Abend weiter zu.",
        "Ein Segler treibt manövrierunfähig vor Amrum. Der Seenotkreuzer läuft aus und nimmt die Besatzung an Bord.",
        "Der Kutter bringt frische Krabben und Schollen zur Fischauktion nach Büsum.",
        "Wegen Nebel fällt die Fähre nach Wyk aus, die Fahrgäste warten am Anleger.",
        "Der Frachter macht am Containerterminal fest, zwei Kräne löschen die Ladung.",
        "Ein Schiff mit großem Tiefgang wartet auf den Lotsen, die Fahrrinne ist gesperrt.",
        "Sturmwarnung für die Elbmündung: Nebel und Orkanböen, Seegang bis vier Meter, die See geht hoch.",
        "Der Leuchtturm bekommt einen neuen Anstrich."};

    /** Texte für die eigenen Regeln der Policy CD_ENTITAETEN_DE; die Regeln kennen nur Umschrift ohne Umlaute. */
    private static final String[] TEXTE_DE = {
        "Der Kutter Hanna fährt 12 Seemeilen nach Husum, vorbei an Westerhever und Amrum. Leuchtturm Kampen meldet am 12.05.2025 Nebel.",
        "MS Seefalke meldet am 13.12.2026 das Leuchtfeuer Fl(2) R 10s auf Position 54#10,5'N 008#17,3'E. Kutter Hanna folgt nach Husum, Kutter Mowe bleibt im Hafen.",
        "Am 3. Dezember 2026 lief die Fahre Uthlande aus Wyk aus. Der Seenotkreuzer Theodor-Storm begleitete den Tonnenleger Konrad bis zum Feuer Blitz weis 10 s.",
        "Kutter Hanna, MS Seefalke und SK Anneliese trafen sich am 24.12.2026 vor Husum. Das Leuchtfeuer Iso W 4s war gut zu sehen."};

    private static final String TEXT_EN = "Captain John Miller of North Sea Shipping Ltd. reported engine trouble near Hamburg on December 13, 2026. "
            + "Coast Guard officer Anna Larsen said the search off the coast of Denmark ended at 6:30 PM. "
            + "Questions about the Port of Rotterdam go to harbour@example.org or call (555) 123-4567.";

    private static final String[] THEMEN = {"", "ferry", "staff", "cabin", "captain", "Fähre", "Personal"};

    /** Eigene Anweisungen für die SQL-Konsole; was dort als Vorlage liegt, kommt aus dem Programm selbst. */
    private static final String[] ANWEISUNGEN = {
        "-- Oracle Text Übersicht\nSELECT idx_name, idx_table, idx_status, idx_docid_count\n  FROM ctx_user_indexes\n ORDER BY idx_name",
        "SELECT SCORE(1) AS punkte, id, text\n  FROM meldung\n WHERE CONTAINS(text, 'sturm OR orkan', 1) > 0\n ORDER BY punkte DESC",
        "SELECT SCORE(1) AS punkte, id, text\n  FROM meldung\n WHERE CONTAINS(text, 'sturm', 1) > 0\n ORDER BY punkte DESC",
        "SELECT SCORE(1) AS punkte, id, text\n  FROM meldung\n WHERE CONTAINS(text, 'nebel AND elbe', 1) > 0\n ORDER BY punkte DESC",
        "SELECT k.name AS kategorie, COUNT(*) AS meldungen\n  FROM meldung m JOIN kategorie k ON k.id = m.kategorie_soll\n WHERE CONTAINS(m.text, 'hafen') > 0\n GROUP BY k.name\n ORDER BY meldungen DESC",
        "SELECT k.name AS kategorie, COUNT(*) AS meldungen\n  FROM meldung m JOIN kategorie k ON k.id = m.kategorie_soll\n WHERE CONTAINS(m.text, 'sturm OR wind OR nebel') > 0\n GROUP BY k.name\n ORDER BY meldungen DESC",
        "SELECT id, ctx_doc.snippet('MELDUNG_IX', ROWIDTOCHAR(ROWID), 'sturm', '[', ']') AS fundstelle\n  FROM meldung\n WHERE CONTAINS(text, 'sturm') > 0\n ORDER BY id",
        "SELECT id, ctx_doc.snippet('MELDUNG_IX', TO_CHAR(id), 'sturm', '[', ']') AS fundstelle\n  FROM meldung\n WHERE CONTAINS(text, 'sturm') > 0\n ORDER BY id",
        "SELECT token_text, SUM(token_count) AS docs\n  FROM \"DR$MELDUNG_IX$I\"\n GROUP BY token_text\n ORDER BY docs DESC\n FETCH FIRST 50 ROWS ONLY",
        "SELECT token_text, SUM(token_count) AS docs\n  FROM \"DR$MELDUNG_IX$I\"\n WHERE token_type = 0\n GROUP BY token_text\n ORDER BY docs DESC\n FETCH FIRST 20 ROWS ONLY",
        "DECLARE\n  n NUMBER;\nBEGIN\n  FOR w IN (SELECT column_value AS wort\n              FROM TABLE(sys.odcivarchar2list('Sturm', 'Nebel', 'Hafen', 'Lotse', 'Kutter'))) LOOP\n"
                + "    n := ctx_query.count_hits('MELDUNG_IX', w.wort);\n    dbms_output.put_line(RPAD(w.wort, 8) || n || ' Meldungen');\n  END LOOP;\nEND;",
        "SELECT id, text\n  FROM meldung\n WHERE CONTAINS(text, 'sturm AND') > 0",
        "SELECT idx_name\n  FROM ctx_user_indexe"};

    private final Mitschnitt m;
    private final CtxSession sitzung;
    private final Connection c;
    private final CtxClassifyDao klassen;
    private final CtxSentimentDao stimmung;
    private final CtxSentimentTrainDao labels;
    private List<Source> quellen = List.of();
    private List<RuleIndex> regeln = List.of();

    MitschnittStaffel3(Mitschnitt m, CtxSession sitzung) {
        this.m = m;
        this.sitzung = sitzung;
        this.c = sitzung.getConnection();
        this.klassen = new CtxClassifyDao(sitzung);
        this.stimmung = new CtxSentimentDao(sitzung);
        this.labels = new CtxSentimentTrainDao(sitzung);
    }

    List<Abschnitt> abschnitte() {
        return List.of(
                new Abschnitt("Module öffnen", () -> m.module("classify", "textanalyse", "console")),
                new Abschnitt("Klassifikatoren", this::klassifikatoren),
                new Abschnitt("Texte zuordnen (MATCHES)", this::zuordnen),
                new Abschnitt("Klassifikatoren auswerten", this::auswerten),
                new Abschnitt("Gruppen und Trainingsformular", this::gruppen),
                new Abschnitt("Entitäten", this::entitaeten),
                new Abschnitt("Stimmung bewerten", this::bewerten),
                new Abschnitt("Stimmung auswerten", this::stimmungAuswerten),
                new Abschnitt("SQL-Konsole", this::konsole));
    }

    // ------------------------------------------------------------------ E08 Klassifikation

    private void klassifikatoren() throws Exception {
        quellen = m.db(klassen::sources);
        regeln = m.db(klassen::ruleIndexes);
        for (RuleIndex r : regeln) {
            m.versuch(r.index + " Regeln", () -> m.db(() -> klassen.rules(r)));
            m.versuch(r.index + " Fehler", () -> m.db(() -> klassen.ruleErrors(r.index)));
            m.versuch(r.index + " Kategorien", () -> {
                String[] t = m.db(() -> klassen.suggestCategoryTable(r, klassen.categoryIds(r)));
                if (t != null) {
                    m.db(() -> klassen.categoryNames(t[0], t[1], t[2]));
                }
            });
        }
    }

    private void zuordnen() throws Exception {
        Source meldungen = quelle(MELDUNGEN);
        for (Source q : quellen) {
            if (q.key != null && q.directText()) {
                m.versuch("Dokumente von " + q.table, () -> m.db(() -> klassen.sampleDocs(q, null, 500)));
            }
        }
        Set<String> texte = new LinkedHashSet<>(List.of(MELDETEXTE));
        List<String> test = m.db(() -> Jdbc.query(c, "SELECT TO_CHAR(id) FROM meldung WHERE teil = 'TEST' ORDER BY id", rs -> rs.getString(1)));
        for (String id : test) {
            m.versuch("Meldung " + id, () -> {
                m.db(() -> klassen.rowidOf(meldungen, id));
                String t = m.db(() -> klassen.docText(meldungen, id));
                if (t != null && !t.isBlank()) {
                    texte.add(t);
                }
            });
        }
        for (RuleIndex r : regeln) {
            for (String t : texte) {
                m.versuch(r.index + " MATCHES", () -> {
                    Set<String> treffer = new LinkedHashSet<>();
                    for (Object[] z : m.db(() -> klassen.matches(r, t))) {
                        if (z[1] != null) {
                            treffer.add((String) z[1]);
                        }
                    }
                    for (String regel : treffer) {
                        m.versuch(r.index + " Markup", () -> m.db(() -> klassen.markup(MELDUNGEN, t, regel)));
                    }
                });
            }
        }
    }

    /** Beide Klassifikatoren gegen die bekannten Kategorien, mit der Soll-Spalte und mit der Zuordnungstabelle. */
    private void auswerten() throws Exception {
        for (RuleIndex r : regeln) {
            if (!KLASSIFIKATOREN.contains(r.index)) {
                continue;
            }
            for (String filter : new String[] {"d.TEIL = 'TEST'", "d.TEIL = 'TRAIN'", ""}) {
                for (boolean spalte : new boolean[] {true, false}) {
                    CtxClassifyDao.EvalSpec s = new CtxClassifyDao.EvalSpec();
                    s.source = quelle(MELDUNGEN);
                    s.fromColumn = spalte;
                    s.actualColumn = "KATEGORIE_SOLL";
                    s.mapTable = "MELDUNG_KATEGORIE";
                    List<String[]> spalten = m.db(() -> klassen.columns(s.mapTable));
                    s.mapDoc = spalten.get(0)[0];
                    s.mapCat = spalten.get(1)[0];
                    s.filter = filter;
                    m.versuch(r.index + " auswerten", () -> m.db(() -> klassen.evaluate(r, s)));
                }
            }
        }
    }

    private void gruppen() throws Exception {
        for (String[] t : m.db(klassen::clusterResults)) {
            m.versuch("Gruppen aus " + t[0], () -> {
                ClusterSet cs = m.db(() -> klassen.loadClusters(t[0], t[1]));
                Set<Long> schluessel = new HashSet<>(); // dieselbe Reihenfolge wie im Reiter „Clustering“
                for (ClusterSet.Doc d : cs.docs) {
                    schluessel.add(d.docid);
                }
                m.db(() -> klassen.previews(quelle(MELDUNGEN), schluessel));
            });
        }
        for (String art : new String[] {"RULE_CLASSIFIER", "SVM_CLASSIFIER"}) {
            m.versuch(art, () -> {
                m.db(() -> klassen.classifierPrefs(art));
                m.db(() -> klassen.objectAttributes(art));
            });
        }
        for (String t : m.db(klassen::tables)) {
            m.versuch("Spalten von " + t, () -> {
                m.db(() -> klassen.columns(t));
                m.db(() -> Jdbc.count(c, "SELECT COUNT(*) FROM " + t));
            });
        }
    }

    // ------------------------------------------------------------------ E09 Textanalyse

    private void entitaeten() throws Exception {
        CtxAnalysisDao d = new CtxAnalysisDao(sitzung);
        Set<String> de = new LinkedHashSet<>(List.of(TEXTE_DE));
        Set<String> en = new LinkedHashSet<>(List.of(TEXT_EN));
        en.addAll(m.db(() -> Jdbc.query(c, "SELECT text FROM meldung_en ORDER BY id", rs -> rs.getString(1))));
        Source funk = quelle("FUNKSPRUCH_IX");
        for (String[] z : m.db(() -> klassen.sampleDocs(funk, null, 500))) {
            m.versuch("Funkspruch " + z[0], () -> de.add(m.db(() -> klassen.docText(funk, z[0]))));
        }
        for (String sprache : new String[] {"english", "german"}) {
            for (String t : de) {
                m.versuch("CD_ENTITAETEN_DE", () -> m.db(() -> d.extract("CD_ENTITAETEN_DE", t, sprache, "")));
            }
        }
        for (String t : en) {
            m.versuch("CD_ENTITAETEN_EN", () -> m.db(() -> d.extract("CD_ENTITAETEN_EN", t, "english", "")));
        }
        for (String t : TEXTE_DE) {
            m.versuch("Nur einzelne Typen", () -> m.db(() -> d.extract("CD_ENTITAETEN_DE", t, "english", "schiffsname,datum")));
        }
    }

    private void bewerten() throws Exception {
        einstellungen();
        List<SentimentClassifier> alle = new ArrayList<>(List.of(SentimentClassifier.STANDARD));
        alle.addAll(m.db(stimmung::classifiers));
        Map<String, String> lexer = m.db(stimmung::lexers);
        for (Source q : quellen) {
            boolean auto = "AUTO_LEXER".equals(lexer.get(q.index));
            boolean bewertungen = q.index.startsWith("CTXS_PRUEF_SA");
            if (q.key == null || !auto && !bewertungen && !q.index.equals(MELDUNGEN)) {
                continue;
            }
            Map<List<String>, Boolean> gesehen = new LinkedHashMap<>();
            for (int anzahl : new int[] {25, 50, 100}) {
                List<String> zeilen = new ArrayList<>();
                m.versuch("Dokumente von " + q.table, () -> {
                    for (CtxSentimentDao.Doc x : m.db(() -> stimmung.docs(q, "", anzahl))) {
                        zeilen.add(x.rowid);
                    }
                });
                if (zeilen.isEmpty() || gesehen.put(zeilen, true) != null) {
                    continue;
                }
                for (SentimentClassifier k : alle) {
                    if (k.standard() && !auto) {
                        continue; // das prüft auch das Programm, bevor es fragt
                    }
                    for (String thema : bewertungen && anzahl == 50 ? THEMEN : new String[] {""}) {
                        m.versuch(k.label() + " auf " + q.index, () -> m.db(() -> stimmung.score(q.index, zeilen,
                                thema.isEmpty() ? null : Collections.singletonList(thema), k, null)));
                    }
                }
            }
        }
    }

    /** Womit trainiert wurde, merkt sich das Programm in einer eigenen Datei; die Auswertung zeigt danach den zurückgehaltenen Teil. */
    private void einstellungen() throws Exception {
        for (Map.Entry<Object, Object> e : gespeichert().entrySet()) {
            String k = String.valueOf(e.getKey());
            if (k.startsWith(Mitschnitt.BENUTZER + ".trained.") || k.startsWith(Mitschnitt.BENUTZER + ".labels.")) {
                m.notiz("einstellung", k + "=" + e.getValue());
            }
        }
    }

    private static Properties gespeichert() throws Exception {
        Properties p = new Properties();
        File f = new File(System.getProperty("user.home"), ".ctxstudio/sentiment.properties");
        if (f.isFile()) {
            try (Reader r = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8)) {
                p.load(r);
            }
        }
        return p;
    }

    private void stimmungAuswerten() throws Exception {
        List<SentimentClassifier> alle = new ArrayList<>(List.of(SentimentClassifier.STANDARD));
        alle.addAll(m.db(stimmung::classifiers));
        Map<String, String> lexer = m.db(stimmung::lexers);
        Properties p = gespeichert();
        for (Source q : quellen) {
            if (!q.index.startsWith("CTXS_PRUEF_SA")) {
                continue;
            }
            LabelSource l = m.db(() -> labels.guessLabels(q));
            if (l == null) {
                continue;
            }
            m.db(() -> labels.columns(l.table));
            for (CtxSentimentTrainDao.Show show : CtxSentimentTrainDao.Show.values()) {
                m.versuch("Bewertungen " + show, () -> m.db(() -> labels.docs(q, l, show, "", 250)));
            }
            Set<Integer> gezaehlt = new TreeSet<>(List.of(0, 20, 25, 30));
            for (SentimentClassifier k : alle) {
                int zurueck = k.standard() ? 0 : zurueckgehalten(p, k.name);
                gezaehlt.add(zurueck);
                if (k.standard() && !"AUTO_LEXER".equals(lexer.get(q.index))) {
                    continue;
                }
                for (CtxSentimentTrainDao.Part teil : zurueck > 0 ? CtxSentimentTrainDao.Part.values() : new CtxSentimentTrainDao.Part[] {CtxSentimentTrainDao.Part.ALL}) {
                    for (boolean neutrale : new boolean[] {false, true}) {
                        CtxSentimentTrainDao.EvalSpec s = new CtxSentimentTrainDao.EvalSpec();
                        s.source = q;
                        s.labels = l;
                        s.cls = k;
                        s.part = teil;
                        s.holdout = zurueck;
                        s.neutralLabels = neutrale;
                        s.baseline = !k.standard();
                        m.versuch(k.label() + " auswerten", () -> m.db(() -> labels.evaluate(s, x -> { })));
                    }
                }
            }
            for (int h : gezaehlt) {
                m.versuch("Bewertungen zählen", () -> m.db(() -> labels.stats(q, l, h)));
            }
        }
    }

    /** Der Anteil in Prozent, der beim Training dieses Klassifizierers zurückgehalten wurde (fünftes Feld des Eintrags). */
    private static int zurueckgehalten(Properties p, String name) {
        String[] f = p.getProperty(Mitschnitt.BENUTZER + ".trained." + name, "").split("\\|", -1);
        return f.length > 4 && f[4].matches("\\d{1,2}") ? Integer.parseInt(f[4]) : 0;
    }

    // ------------------------------------------------------------------ E10 SQL-Konsole

    private void konsole() throws Exception {
        List<String> alle = new ArrayList<>();
        Field f = SqlConsoleModule.class.getDeclaredField("SNIPPETS");
        f.setAccessible(true);
        for (String[] vorlage : (String[][]) f.get(null)) {
            // „Lexer DE“, „Wordlist“ und „Stoplist“ legen etwas an, „Top-Tokens“ nennt einen Index, den es nicht gibt
            if (!vorlage[1].contains("MY_") && !vorlage[1].contains("ctx_ddl.create")) {
                alle.add(vorlage[1]);
            }
        }
        alle.addAll(List.of(ANWEISUNGEN));
        SqlRunner r = new SqlRunner(sitzung);
        for (String sql : alle) {
            m.vergessen(); // die Zeilen von DBMS_OUTPUT gehören zu der Anweisung davor, also muss jede in der Datei stehen
            m.versuch("SQL-Konsole", () -> {
                SqlResult e = m.db(() -> r.run(sql, 500, true));
                System.out.println(sql.lines().filter(z -> !z.startsWith("--")).findFirst().orElse("") + " … " + (e.query ? e.rows.size() + " Zeilen" : "ausgeführt"));
            });
        }
    }

    private Source quelle(String index) {
        return quellen.stream().filter(q -> q.index.equals(index)).findFirst().orElseThrow(() -> new IllegalStateException("Kein Index " + index));
    }
}
