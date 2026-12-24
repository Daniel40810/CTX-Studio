<p align="center">
  <img src="docs/bilder/banner.png" alt="CTX Studio Deluxe – Oracle Text Laboratory" width="100%">
</p>

<p align="center">
  <img alt="Java 21" src="https://img.shields.io/badge/Java-21-00B5AD?style=for-the-badge">
  <img alt="Code Java 8 kompatibel" src="https://img.shields.io/badge/Code-Java%208%20kompatibel-01676A?style=for-the-badge">
  <img alt="Oracle Database 21c" src="https://img.shields.io/badge/Oracle%20Database-21c-8B0024?style=for-the-badge">
  <img alt="Oracle Text 21.3" src="https://img.shields.io/badge/Oracle%20Text-CTXSYS%2021.3-CC0066?style=for-the-badge">
  <img alt="Swing im F-Style" src="https://img.shields.io/badge/Swing-F--Style-1A222D?style=for-the-badge">
  <img alt="Windows-Exe per jpackage" src="https://img.shields.io/badge/Windows-Exe%20per%20jpackage-B98612?style=for-the-badge">
</p>

<p align="center">
  <b>Ein Labor für Oracle Text.</b> Indizes bauen und pflegen, Abfragen ausprobieren und erklären lassen,<br>
  Dokumente durchleuchten, Thesauri als Netz bearbeiten, klassifizieren, clustern und Stimmungen messen –<br>
  in einer dunklen Swing-Oberfläche im F-Style, mit Live-DDL zu jedem Schritt.
</p>

<p align="center">
  <img src="docs/bilder/dashboard.jpg" alt="Dashboard – Zustand aller Text-Indizes auf einen Blick" width="94%">
</p>

## Was drin ist

| | Modul | Was es kann |
|:-:|---|---|
| <img src="docs/bilder/glyphs/start.png" width="32"> | **Start** | Kennzahlen, Schnellstart-Kacheln, Umgebungscheck (Oracle Text, CTXAPP, CTX_DDL, CREATE JOB) |
| <img src="docs/bilder/glyphs/index.png" width="32"> | **Index-Manager** | CONTEXT, CTXCAT und CTXRULE: Wizard mit Live-DDL, Sync, Optimize, Rebuild, Wartungsjobs, DDL, Größe, Fehler |
| <img src="docs/bilder/glyphs/preferences.png" width="32"> | **Preferences** | Baukasten aus dem Dictionary: Attribut-Preferences, Stoplists, Section Groups, MULTI_LEXER, Vorlagen, Test-Werkbank |
| <img src="docs/bilder/glyphs/query.png" width="32"> | **Query-Labor** | CONTAINS und CATSEARCH mit Operator-Palette, Score, Snippets, Markup, COUNT_HITS und Explain-Baum |
| <img src="docs/bilder/glyphs/dokumente.png" width="32"> | **Dokumente** | Basistabelle mit Indexstatus je Zeile; Text, Markup, Highlight, Snippet, Tokens; Analyse von Sprache, Stämmen, Phrasen, Wortarten |
| <img src="docs/bilder/glyphs/thesaurus.png" width="32"> | **Thesaurus** | CTX_THES als Begriffskarte mit Entwurf und Live-DDL, Expansion, Federnetz, Import und Export im ctxload-Format |
| <img src="docs/bilder/glyphs/klassifikation.png" width="32"> | **Klassifikation** | CTXRULE-Regeln mit Sync, MATCHES, Auswertung mit Verwechslungsmatrix, Training (Regeln/SVM), Clustering |
| <img src="docs/bilder/glyphs/textanalyse.png" width="32"> | **Textanalyse** | CTX_ENTITY-Extraktion mit Regeln, Stopp-Entitäten und Wörterbuch; Sentiment testen, labeln, trainieren, auswerten |
| <img src="docs/bilder/glyphs/dashboard.png" width="32"> | **Dashboard** | Belegung, Pflegezustand und Fehler aller Indizes; ein Index im Detail mit Top-Tokens und Fragmentierung |
| <img src="docs/bilder/glyphs/konsole.png" width="32"> | **SQL-Konsole** | Highlighting, Strg+Enter, DBMS_OUTPUT, CSV-Export, Oracle-Text-Vorlagen |

Alles Eigenbau: kein Fremd-JAR außer dem Oracle-Treiber, alle Symbole in Java2D gemalt, Diagramme selbst gezeichnet,
jedes Statement im Protokoll und als Session-Script exportierbar.

## Rundgang

<table>
<tr>
<td width="50%" valign="top"><img src="docs/bilder/dashboard-index.jpg" alt="Dashboard · Index"><br><sub><b>Dashboard · Index</b> – Top-Tokens direkt aus $I, Token-Typen mit Bedeutung, INDEX_STATS</sub></td>
<td width="50%" valign="top"><img src="docs/bilder/index-manager.jpg" alt="Index-Manager"><br><sub><b>Index-Manager</b> – alle Indizes mit Status, Pending, Fehlern; Sync, Optimieren, Rebuild, Planen</sub></td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/bilder/query.jpg" alt="Query-Labor"><br><sub><b>Query-Labor</b> – CONTAINS mit Operator-Palette, Score, Snippets und Hervorhebung im Dokument</sub></td>
<td width="50%" valign="top"><img src="docs/bilder/preferences.jpg" alt="Preferences"><br><sub><b>Preferences</b> – Baukasten aus dem Oracle-Text-Dictionary, Live-DDL zu jeder Änderung</sub></td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/bilder/thesaurus.jpg" alt="Thesaurus"><br><sub><b>Thesaurus</b> – der ganze Thesaurus als Federnetz: BT → NT, RT, Synonyme</sub></td>
<td width="50%" valign="top"><img src="docs/bilder/klassifikation.jpg" alt="Klassifikation"><br><sub><b>Klassifikation</b> – gespeichertes KMEAN-Clustering als Cluster-Karte mit Begriffen und Dokumenten</sub></td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/bilder/textanalyse.jpg" alt="Textanalyse"><br><sub><b>Textanalyse</b> – trainierter Sentiment-Klassifizierer bewertet 40 Dokumente</sub></td>
<td width="50%" valign="top"><img src="docs/bilder/start.jpg" alt="Start"><br><sub><b>Start</b> – Kennzahlen, Schnellstart und Umgebungscheck nach dem Verbinden</sub></td>
</tr>
</table>

## Schnellstart

**Voraussetzungen:** Oracle Database mit Oracle Text (entwickelt und geprüft mit 21c, CTXSYS 21.3), JDK 21, NetBeans mit Ant.
Der Code ist Java-8-kompatibel (geprüft mit `javac --release 8`).

**Starten:** `com.dan.ctxstudio.app.CtxStudio` (in `project.properties` als `main.class` eingetragen) – in NetBeans
einfach *Run*. Das Fenster startet maximiert; über das Zahnrad ein Verbindungsprofil anlegen und verbinden.

### Oracle-JDBC-Treiber

Der Treiber ist nicht im Projekt enthalten. Drei Möglichkeiten:

1. `ojdbc8.jar` / `ojdbc11.jar` in den Ordner `lib/` legen (wird automatisch gefunden), oder
2. im Verbindungsprofil unter „Treiber“ den Pfad zur JAR angeben, oder
3. in NetBeans unter *Libraries* hinzufügen.

Profile liegen in `~/.ctxstudio/profiles.properties` (Passwort nur, wenn gewünscht, Base64 – nicht verschlüsselt).

Empfohlene Rechte für den DB-Benutzer: Rolle `CTXAPP`, für Wartungsjobs zusätzlich `CREATE JOB`.

### Exe (Abbild mit eigener Java-Laufzeit)

**In NetBeans:** im Fenster *Files* Rechtsklick auf `build.xml` → *Run Target* → *Other Targets* → **`exe`**. Es entsteht der
Ordner `exe\CTX_Studio` mit `CTX_Studio.exe`, Programmsymbol, Oracle-Treiber aus `lib` und eigener Java-Laufzeit (rund 94 MB).
Der Zielrechner braucht kein Java; der Ordner gehört als Ganzes zusammen. `ant clean` lässt ihn stehen.

**Ohne NetBeans:** `tools\abbild.cmd [<Version>]` – Doppelklick genügt (Version dann 1.0.0). Ablauf wie im Steuerhaus: `ant clean jar`,
Programmsymbol aus dem Code (`dev.IconExport` malt `icons.AppIcon` nach `build\symbol\CTX_Studio.ico`, 16 bis 256 Pixel),
dann jpackage. Ergebnis: `dist\abbild\CTX Studio Deluxe\CTX Studio Deluxe.exe` (Ordner mit `app\` und `runtime\`,
rund 94 MB, läuft ohne installiertes Java). Der Treiber `lib\ojdbc11.jar` (oder `ojdbc8.jar`) kommt mit und steht im
Abbild auf dem Classpath. Ist das WiX Toolset 3 da (`candle.exe`), entsteht zusätzlich ein Installationsprogramm
`dist\abbild\CTX Studio Deluxe-<Version>.exe` (Startmenü „CTX Studio“, Desktop-Verknüpfung, feste Upgrade-UUID).
Protokoll: `logs\abbild.log` (`ant clean` löscht `dist\`). Die Laufzeit enthält `java.se` und `jdk.localedata`
(Sprachdaten de/en) – ohne `jdk.localedata` formatiert `Locale.GERMANY` im Abbild wie Englisch (2,695 statt 2.695).

Programmsymbol: `icons.AppIcon` – Seite mit Lupe aus `FGlyph.INDEX` auf dunklem Teal→Wein-Glas mit Goldkante, in jeder
Größe gemalt (unter 32 px vereinfacht). Das Hauptfenster setzt es für Taskleiste und Alt+Tab (`setIconImages`) und links
in der Titelleiste.

> [!TIP]
> **An der Datenbank gelernt** – ein paar Oracle-Text-Eigenheiten, die das Studio abfängt (Einzelheiten in den Modulen unten):
> - `CTX_CLS.CLUSTERING` mit KMEAN scheitert, solange die Sitzung ein Komma als Dezimalzeichen hat – das Studio setzt `NLS_NUMERIC_CHARACTERS` selbst.
> - `CTX_ENTITY.IMPORT_DICTIONARY` überliest hinter jedem 270-Zeichen-Stück ein Zeichen.
> - `IDX_DOCID_COUNT` bleibt bei CTXCAT auf dem Stand des CREATE INDEX – gezählt wird aus `DR$ROWID`.
> - `CTX_REPORT.INDEX_STATS` gibt es nur für CONTEXT; Präfix-Tokens stellen schnell die Mehrheit im \$I.
> - `CTX_CLS.SA_TRAIN_MODEL` verlangt einen NUMBER-Schlüssel (sonst DRG-50504).

## Fahrplan

| Stufe | Inhalt | Stand |
|---|---|:-:|
| Grundgerüst | DAL mit eigenem DB-Thread, Index-Manager, Query-Labor, SQL-Konsole | ✅ |
| A – C | Preferences-Baukasten: Attribut-Preferences, Stoplists, Section Groups, MULTI_LEXER, Vorlagen | ✅ |
| D1 – D2 | Dokumente: Basistabelle mit Status, Text/Markup/Highlight/Snippet/Tokens, Analyse | ✅ |
| E1 – E2 | Thesaurus: Pflege mit Entwurf, Expansion, Federnetz, Import und Export | ✅ |
| F1 | Klassifikation: Regeln, MATCHES, Auswertung, Training, Clustering | ✅ |
| F2 | Textanalyse: Extraktion (F2a), Sentiment (F2b) | ✅ |
| G0 – G2a | Dashboard: DB-Prüfung, Übersicht, Index im Detail | ✅ |
| G2b | Token-Detail über `TOKEN_INFO` mit Dokumenten und Positionen, Schnappschüsse für den Verlauf | ⏳ |
| G3 | Abfrage-Statistik: Studio-eigenes Abfrage-Protokoll, Oracles Query-Statistik je Index | ⏳ |

## Module im Detail

<details>
<summary><img src="docs/bilder/glyphs/start.png" width="20" align="top"> <b>Start und Index-Manager</b></summary>

- **Start**: Kennzahlen, Schnellstart-Kacheln, Umgebungscheck (Oracle Text, CTXAPP, CTX_DDL, CREATE JOB)
- **Index-Manager**: Liste aus `CTX_USER_INDEXES` mit Status/Pending/Fehler; Sync, Optimize (FAST/FULL/REBUILD/TOKEN/TOKEN_TYPE), Rebuild, Drop (inkl. FORCE); Wizard mit Live-DDL; Reiter DDL (`CTX_REPORT.CREATE_INDEX_SCRIPT`), Beschreibung (`DESCRIBE_INDEX`), Größe (`INDEX_SIZE`, `INDEX_STATS`), Fehler, Wartungsjobs über `DBMS_SCHEDULER`; Fragmentierungsmessung über `DR$…$I`. Ausstehende Änderungen aus `CTX_USER_PENDING` und – ab COMPATIBLE 20, wo Oracle Text sie je Index führt – aus `DR$<index>$C`; lokal partitionierte Indizes zählen ihre DocIDs aus `CTX_USER_INDEX_PARTITIONS`. Fehlerliste: Doppelklick öffnet das Dokument im Modul Dokumente

</details>

<details>
<summary><img src="docs/bilder/glyphs/preferences.png" width="20" align="top"> <b>Preferences-Baukasten (Stufen A–C)</b></summary>

- **Preferences (Stufe A)**: Katalog aus eigenen Preferences und CTXSYS-Vorgaben (schreibgeschützt, als Kopiervorlage); datengetriebener Attribut-Editor aus `CTX_OBJECT_ATTRIBUTES`/`CTX_OBJECT_ATTRIBUTE_LOV` mit Prüfung von Pflicht, Typ, Grenzen und Werte-Listen; Live-DDL; Neu/Kopieren/Speichern (`SET_ATTRIBUTE`/`UNSET_ATTRIBUTE`)/Löschen; Übergabe an den Index-Wizard; Test-Werkbank: `CTX_DOC.POLICY_TOKENS` über die temporäre Policy `CTXS_TEST_POLICY` (auch für ungespeicherte Lexer-Entwürfe, als `CTXS_TEST_LEXER`), beides wird sofort wieder entfernt. Präfix `CTXS_TEST_` ist reserviert.
- **Preferences (Stufe B1 – Stoplists)**: Stoplists aus `CTX_STOPLISTS`/`CTX_STOPWORDS` im selben Katalog (eigener Namensraum); Editor mit Reitern Wörter/Klassen/Themen (Themen nur `BASIC_STOPLIST`, Sprache je Wort bei `MULTI_STOPLIST`, Vorgabe `ALL`); viele Einträge auf einmal (eine Zeile je Eintrag, auch aus der Zwischenablage, Duplikate werden erkannt); Speichern als `REMOVE_*` + `ADD_STOPWORD`/`ADD_STOPCLASS`/`ADD_STOPTHEME`; „Zu Index …“ überträgt Stoppwörter ohne Rebuild per `ALTER INDEX … PARAMETERS ('add stopword …')` mit Vorschau; Test-Werkbank auch mit ungespeichertem Stoplist-Entwurf (temporär `CTXS_TEST_STOPLIST`).
- **Preferences (Stufe B2 – Section Groups)**: Section Groups aus `CTX_SECTION_GROUPS`/`CTX_SECTIONS` im selben Katalog (eigener Namensraum); erlaubte Section-Arten je Gruppentyp datengetrieben aus `CTX_OBJECT_ATTRIBUTES` (z. B. Attribut nur bei XML, Stop nur bei AUTO, NULL nur Spezial); viele Sections auf einmal (`TAG` oder `NAME=TAG`, Feld sichtbar/unsichtbar, SDATA-Datentyp); Speichern als `REMOVE_SECTION` (über Name, sonst ID) vor `ADD_*_SECTION`; „Zu Index …“ überträgt Zone-, Feld-, Attribut- und Stop-Sections ohne Rebuild per `ALTER INDEX … PARAMETERS ('add … section …')`, nur auf Indizes mit passender Section Group, schon vorhandene (`CTX_USER_INDEX_SECTIONS`) werden übersprungen. Interne Sections der CTXSYS-Vorlagen (z. B. JSON_SEARCH_GROUP) werden beim Kopieren nicht übernommen. Gruppen- und Section-Attribute (`JSON_ENABLE`, `OPTIMIZED_FOR`, `READ_ONLY` …) sind im Dictionary nicht lesbar und werden deshalb nicht bearbeitet.
- **Preferences (Stufe C1 – MULTI_LEXER)**: eigener Editor für MULTI_LEXER (hat keine eigenen Attribute) mit Sub-Lexern aus `CTX_SUB_LEXERS`: Sprache (Liste aus `V$NLS_VALID_VALUES`, sonst feste Liste), Sub-Lexer (nur eigene, kein MULTI_LEXER), Alternativwert, sprachabhängig; Speichern als `REMOVE_SUB_LEXER`, `UPDATE_SUB_LEXER` (DEFAULT und reiner Sub-Lexer-Tausch), `ADD_SUB_LEXER`; DEFAULT lässt sich nicht entfernen; „Zu Index …“ überträgt neue Sprachen ohne Rebuild per `ALTER INDEX … PARAMETERS ('ADD SUB_LEXER … LANGUAGE …')`, schon vorhandene (`CTX_USER_INDEX_SUB_LEXERS`) werden übersprungen. Jeder Lexer zeigt „Verwendet als Sub-Lexer in“; Löschen eines verwendeten Lexers wird mit Hinweis verhindert. Test-Werkbank: Sprachauswahl, MULTI_LEXER-Entwürfe, „Alle Sprachen“ als Sprachvergleich (DEFAULT wird ausdrücklich übergeben, ohne Sprache gilt die Sitzungssprache). Index-Wizard: Sprach-, Format- und Zeichensatzspalte (`LANGUAGE/FORMAT/CHARSET COLUMN`), bei MULTI_LEXER ist die Sprachspalte Pflicht und wird vorgeschlagen.
- **Preferences (Stufe C2 – Vorlagen)**: Vorlagen als JSON-Dateien unter `~/.ctxstudio/templates/` (Format `ctxstudio-template/1`), je Vorlage ein oder mehrere Einträge (Attribut-Preferences, Stoplists, Section Groups, MULTI_LEXER) mit Platzhalter `{P}` im Namen – auch in Sub-Lexer-Verweisen. Fünf Werksvorlagen (Deutsch, Englisch, Mehrsprachig DE/EN, HTML-Dokumente, JSON-Suche) werden beim ersten Start installiert und lassen sich wiederherstellen. Katalog-Abschnitt „Vorlagen“ mit Vorschau und Live-DDL; „Anwenden …“ mit Präfix, Konflikt- und Verweisprüfung, alles-oder-nichts (scheitert ein Eintrag, werden die schon angelegten wieder entfernt) und optional direkt in den Index-Wizard mit vorgewählten Einträgen; „Als Vorlage …“ speichert jeden Eintrag (auch CTXSYS), ein MULTI_LEXER nimmt auf Wunsch seine Sub-Lexer mit. Nur in Vorlagen: Gruppen-Attribute (`SET_SEC_GRP_ATTR`, z. B. `JSON_ENABLE`) und Section-Attribute (`SET_SECTION_ATTRIBUTE`), da im Dictionary nicht lesbar.

</details>

<details>
<summary><img src="docs/bilder/glyphs/query.png" width="20" align="top"> <b>Query-Labor</b></summary>

- **Query-Labor**: CONTAINS-/CATSEARCH-Abfragen, Operator-Palette (Klick oder Drag & Drop, inkl. Progressive Relaxation), Score-Balken, Snippets (`CTX_DOC.SNIPPET`), Markup-Vorschau (`CTX_DOC.MARKUP`), `COUNT_HITS`, Explain-Baum (`CTX_QUERY.EXPLAIN`, Tabelle `CTXS_EXPLAIN` wird nach Rückfrage angelegt), Verlauf

</details>

<details>
<summary><img src="docs/bilder/glyphs/dokumente.png" width="20" align="top"> <b>Dokumente (Stufen D1–D2)</b></summary>

- **Dokumente (Stufe D1)**: Basistabelle eines CONTEXT-Index (auch CONTEXT2 und lokal partitioniert) seitenweise blättern, optional mit CONTAINS-Filter (nach Score) oder „Nur Probleme“; Status je Zeile: indexiert (`DR$…$K`), ausstehend (`CTX_USER_PENDING` bzw. `DR$…$C`), Fehler (`CTX_USER_INDEX_ERRORS`), nicht im Index. Schlüssel intern immer ROWID (`ctx_doc.set_key_type('ROWID')`), angezeigt wird der Primärschlüssel. Reiter je Dokument: Text (`CTX_DOC.FILTER`, Klartext oder HTML-Ausgabe des Filters, gerendert auf weißem Papier), Markup (`CTX_DOC.MARKUP` mit Sprung von Treffer zu Treffer), Highlight (`CTX_DOC.HIGHLIGHT`, Offsets mit Textauszug, Doppelklick markiert die Stelle im Text), Snippet (`CTX_DOC.SNIPPET` mit Tags, Trenner, Radius, Länge), Tokens (`CTX_DOC.TOKENS`, auch nach Häufigkeit; Doppelklick sucht das Token). Nur In-Memory-Varianten – keine Ergebnistabellen im Schema. Rechts Steckbrief (Datastore mit Herkunft des Textes, Filter, Lexer …, Bestand) und Live-SQL, das so auch in der SQL-Konsole läuft. Verknüpft mit Query-Labor (in beide Richtungen) und Fehlerliste des Index-Managers. Themen und Gist fehlen bewusst: Wissensbasis nicht installiert, Funktionen von Oracle seit 11.2 abgekündigt.
- **Dokumente (Stufe D2 – Analyse)**: Reiter Analyse für das gewählte Dokument (dessen Klartext) oder eigenen Text. Sprache (`POLICY_LANGUAGES`, Score je Sprache), Stämme (`POLICY_STEMS`), Nominalphrasen (`POLICY_NOUN_PHRASES`, zu Phrasen gruppiert), Wortarten (`POLICY_PART_OF_SPEECH`, Text farbig nach Wortart). Diese vier verlangen eine Policy mit AUTO_LEXER (BASIC_LEXER: DRG-11147…11149/DRG-52404, Entity-Policies: DRG-13706) – ohne eigene nutzt das Studio die temporäre Policy `CTXS_TEST_ANALYSE` (Lexer `CTXS_TEST_AUTOLEX`): angelegt beim ersten Bedarf, behalten für die Sitzung und beim Trennen bzw. Beenden entfernt; sie erscheint weder im Index-Manager noch in der Policy-Auswahl. Gemessen (21.3): Der erste Aufruf auf einer frisch angelegten AUTO_LEXER-Policy lädt das Lexikon (~8,5 s), jeder weitere auf derselben Policy kostet Millisekunden – bis F2b1 wurde sie je Aufruf neu angelegt, sodass jede Analyse einige Sekunden dauerte. Jetzt wartet nur der erste Aufruf je Sitzung. Entitäten (`CTX_ENTITY.EXTRACT` mit den Extraktions-Policies, XML wird als Tabelle und farbig im Text gezeigt; EXTRACT liefert 0-basierte Offsets, angezeigt 1-basiert). Sentiment (`SENTIMENT_AGGREGATE`, gesamt und je Thema, −100 … +100, Standard- oder trainierter Klassifizierer) nur für Index-Dokumente; der Standard-Klassifizierer braucht einen Index mit AUTO_LEXER (sonst DRG-11155, mit Erklärung) und rechnet seit F2b1 in der erkannten Sprache des Dokuments (siehe Textanalyse F2b1) – die Zeile darunter nennt sie („bewertet als“). Die Auswahl listet trainierte Klassifizierer (früher fälschlich SENTIMENT_CLASSIFIER-Preferences). `CTX_DOC.SENTIMENT` (Abschnitte) braucht eine Ergebnistabelle und ist deshalb nicht eingebaut. Doppelklick auf eine Fundstelle zeigt sie im Reiter Text.

</details>

<details>
<summary><img src="docs/bilder/glyphs/thesaurus.png" width="20" align="top"> <b>Thesaurus (Stufen E1–E2)</b></summary>

- **Thesaurus (Stufe E1)**: eigene Thesauri aus `CTX_USER_THESAURI` mit Begriffszahl; Anlegen (mit oder ohne Unterscheidung von Groß-/Kleinschreibung), Umbenennen, Leeren (`ALTER_THESAURUS … TRUNCATE`) und Löschen wirken sofort, mit Rückfrage. Begriffe aus `CTX_USER_THES_PHRASES`, Beziehungen aus einem einzigen `EXPORT_THESAURUS`-Aufruf (ctxload-Format) – links als Hierarchie (Oberbegriffe → Unterbegriffe mit Art generisch/Teil/Instanz, Begriffe ohne Hierarchie in eigener Gruppe) oder A–Z, mit Filter. Begriffskarte: Vorzugsbegriff und Synonymring, BT/NT (auch G/P/I), RT, Übersetzungen je Sprache, Scope Note; Änderungen sammeln sich als Entwurf mit Live-DDL (je Änderung ein CTX_THES-Aufruf: `CREATE_PHRASE`, `CREATE_RELATION` – legt unbekannte Zielbegriffe an –, `DROP_RELATION`, `ALTER_PHRASE … PT/SN`, `CREATE_/DROP_TRANSLATION`, `DROP_PHRASE`), entfernte Beziehungen bleiben durchgestrichen sichtbar und lassen sich zurückholen; eine Gegenänderung hebt die ausstehende auf. „Speichern“ führt die Aufrufe einzeln aus und hält beim ersten Fehler an. Umbenennen eines Begriffs (`ALTER_PHRASE … RENAME`) wirkt sofort, nur ohne ausstehende Änderungen. Groß-/Kleinschreibung steht in keinem View – das Studio prüft sie mit `HAS_RELATION` auf einen Begriff in anderer Schreibweise; ohne Unterscheidung werden neue Begriffe wie bei Oracle großgeschrieben. Expansion: Oracles eigene CTX_THES-Prozeduren (SYN, PT, BT/NT mit G/P/I und Ebene, RT, TT, TR, TRSYN) mit Ebene und Beziehung je Zeile, dazu der String der Funktionsform und der passende CONTAINS-Ausdruck; gegen einen CONTEXT-Index `COUNT_HITS` des bloßen Begriffs gegen den Operator, „Im Query-Labor“ übergibt die Abfrage. Ohne Thesaurusnamen nutzen die Operatoren den Thesaurus DEFAULT – das Modul zeigt an, ob es ihn gibt. Bekannte Oracle-Eigenheiten: eine Scope Note lässt sich nur ersetzen, nicht löschen (DRG-10101); `DROP_RELATION … SYN` nimmt den Begriff aus seinem Ring; `IMPORT_THESAURUS` verschluckt in 21c nach einer Zeile mit Umlauten so viele Zeichen am Anfang der nächsten Zeile, wie Umlaute darin stehen (aus TONNE nach `UF MANDRÄNKE` wird ONNE) – deshalb baut der Import in E2 mit eigenen Aufrufen auf.
- **Thesaurus (Stufe E2 – Netz und Austausch)**: Reiter „Netz“: Umgebung des gewählten Begriffs (2 Ebenen) oder der ganze Thesaurus bis 200 Begriffe als Federnetz in Java2D – Begriffe als Glas-Pillen, BT → NT als Pfeil (mit generisch/Teil/Instanz), RT gestrichelt, Synonyme als Stern um den Vorzugsbegriff (PT-Abzeichen), Übersetzungen als Sprachkürzel; Entwurfsstand: neue Begriffe und Beziehungen türkis, entfernte gepunktet. Federn je Beziehungsart, Abstoßung, Schwerkraft zur Mitte und ein Zug „Oberbegriff oben“; die Animation hält an, sobald das Netz ruht. Ziehen verschiebt und pinnt, Hintergrund ziehen verschiebt die Ansicht, Mausrad zoomt, Doppelklick springt zum Begriff (Baum und Begriffskarte ziehen mit), Shift+Ziehen auf einen anderen Begriff öffnet den Beziehungsdialog mit vorgewähltem Ziel; „Neu anordnen“ löst alle Pins, „Einpassen“ zeigt alles. Austausch links unter der Auswahl: **Export** schreibt `EXPORT_THESAURUS` als UTF-8-Datei; **Import** liest Dateien im ctxload-Format (UTF-8 mit/ohne BOM, sonst Windows-1252) mit eigenem Parser – auch USE/SEE/PT, UF, mehrzeilige Scope Notes, gestufte Hierarchie NT1/NT2 …, vorangestelltes TT –, zeigt Kennzahlen, Auffälligkeiten mit Zeilennummer (unbekannte Schlüsselwörter, Selbstbezüge, reservierte Wörter, Einträge über 255 Byte, doppelte Vorzugsbegriffe) und die erzeugten Aufrufe; **Kopie** baut den gespeicherten Stand unter neuem Namen nach. Angelegt wird nicht mit `IMPORT_THESAURUS` (Umlaut-Fehler, s. E1), sondern mit eigenen CTX_THES-Aufrufen in Blöcken zu 250: Begriffe, Hierarchie und RT je einmal, Synonymringe als Stern mit anschließendem PT, Übersetzungen, Scope Notes (auf 2000 Byte gekürzt). Ohne Groß-/Kleinschreibung werden Begriffe vorab großgeschrieben (Zeichen für Zeichen, „ß“ bleibt wie bei Oracle) und zusammenfallende zusammengeführt. Neuer Thesaurus: scheitert ein Aufruf, wird er wieder gelöscht und die Meldung nennt den Aufruf. „Vorhandenen ersetzen“ baut erst unter `CTXS_TEST_THES` auf und löscht und benennt danach um – scheitert der Aufbau, bleibt das Original unverändert. Export und Kopie arbeiten auf dem gespeicherten Stand und sind bei ungespeicherten Änderungen gesperrt. Gemessen: rund 0,5 ms je CTX_THES-Aufruf.

</details>

<details>
<summary><img src="docs/bilder/glyphs/klassifikation.png" width="20" align="top"> <b>Klassifikation und Clustering (Stufe F1)</b></summary>

- **Klassifikation (Stufe F1 – Klassifikation und Clustering)**: links alle Klassifikatoren (CTXRULE-Indizes mit Regeltabelle, Art Regeln/SVM, Zeilen, ausstehend, Fehler) und gespeicherte Clusterings (Tabellenpaare, erkannt an den Spalten von CTX_CLS). Namen der Kategorien aus einer Namenstabelle je Klassifikator – das Studio schlägt beim ersten Öffnen eine passende vor – die Regeltabelle selbst, wenn sie Namen hat, sonst eine, die nach der Kategoriespalte heißt (`KATEGORIE_ID` → `KATEGORIE`) oder nach Kategorien klingt und alle Nummern kennt, zuletzt eine mit genau einer Zeile je Kategorie; passt keine, bleiben die Nummern. „Namen“ ändert sie; Zuordnung und Auswertungs-Einstellungen liegen in `~/.ctxstudio/klassifikation.properties`. **Regeln**: Regeltabelle als Entwurf (Neu, Ändern direkt in der Zelle, Entfernen/Zurückholen) mit Live-DDL; „Speichern“ führt alle Änderungen in einer Transaktion aus, schreibt sie fest und synchronisiert den CTXRULE-Index (MATCHES sieht Änderungen erst nach dem Sync; ausstehend steht in `CTX_USER_PENDING`). Fehler je Regel aus `CTX_USER_INDEX_ERRORS`; „Abfrage“ öffnet eine Regel als CONTAINS im Query-Labor. SVM-Klassifikatoren sind nur lesbar. **MATCHES**: eigener Text oder ein Dokument einer Dokumentquelle gegen den Klassifikator – greifende Regeln mit Konfidenz bzw. MATCH_SCORE je Kategorie, beste Kategorie, und für eine markierte Regel per `CTX_DOC.POLICY_MARKUP` (Regel als Abfrage, Lexer der Quelle), welche Wörter sie trifft. **Auswertung**: Soll-Kategorie aus einer Spalte oder einer Zuordnungstabelle, optional mit Filter; Vorhersage per MATCHES-Join (Regeln: höchste Summe der Konfidenzen, SVM: höchster Score); Treffergenauigkeit, Abdeckung, Precision/Recall/F1 je Kategorie, Verwechslungsmatrix (Klick auf eine Zelle listet die Dokumente) und Fehlklassifizierungen (Doppelklick öffnet das Dokument im Modul Dokumente, „MATCHES“ prüft es in der Werkbank). **Training**: `CTX_CLS.TRAIN` mit Regeln oder SVM, vorhandener oder neuer Classifier-Preference (Attribute aus `CTX_OBJECT_ATTRIBUTES`), neue Ergebnistabelle und optional neuer CTXRULE-Index; Holdout (Standard 20 %) hält reproduzierbar über `ORA_HASH` des Schlüssels Dokumente zurück (temporäre View `CTXS_TEST_TRAIN_V`) und wird danach als Filter der Auswertung gesetzt – nach dem Training geht es direkt zur Auswertung. „Ersetzen“ baut unter `CTXS_TEST_KLASSE`/`CTXS_TEST_KLASSE_IX` auf und löscht erst danach das Original und benennt um. Scheitert etwas, werden die neuen Objekte wieder entfernt. **Clustering**: `CTX_CLS.CLUSTERING` im Speicher mit KMEAN (Zahl der Cluster) oder TEXTK (Tiefe, Ähnlichkeit), ganzer Index oder CONTAINS-Teilmenge; Cluster-Karte (Fläche nach Dokumenten, Farbe nach Qualität, KMEAN-Hierarchie als gestrichelte Hüllen), Begriffe und Dokumente je Cluster (Doppelklick öffnet das Dokument); „Speichern“ legt zwei Tabellen mit Oracles Struktur an, gespeicherte Ergebnisse lassen sich öffnen und löschen. Geprüfte Oracle-Eigenheiten: KMEAN scheitert, solange die Sitzung ein Komma als Dezimalzeichen hat (ORA-00936 in `drvodm.odm_genmodel` bzw. DRG-00100) und lässt dann ein `DRCL…`-Mining-Modell liegen – das Studio ruft CTX_CLS deshalb immer mit `NLS_NUMERIC_CHARACTERS = '.,'` auf und entfernt nach einem Fehler neu entstandene DRCL-Modelle; ein SVM-Training legt ein `DRM$…`-Mining-Modell an, das der CTXRULE-Index bei jeder Abfrage braucht und das Oracle mit `DROP INDEX` selbst löscht; die Ausgabe von CLUSTERING im Speicher wird per `DBMS_LOB.WRITEAPPEND` gesammelt, weil `clob := clob || …` jenseits von 32 KB mit ORA-06502 scheitert.

</details>

<details>
<summary><img src="docs/bilder/glyphs/textanalyse.png" width="20" align="top"> <b>Textanalyse: Extraktion und Sentiment (Stufen F2a–F2b)</b></summary>

- **Textanalyse (Stufe F2a – Extraktions-Policies)**: links die Extraktions-Policies aus `CTX_USER_EXTRACT_POLICIES` mit Lexer, eingebauten Regeln/Wörterbuch, Zahl der Regeln und Stopp-Entitäten und Hinweis auf nicht Kompiliertes; Neu (Name, AUTO_LEXER-Preference oder Standard, Oracles Regeln/Wörterbuch an/aus, Live-DDL), Kopieren (Einstellungen, Regeln, Stopp-Entitäten; die Studio-Kopie des Wörterbuchs kommt als Entwurf mit), Löschen, Kompilieren. Regeln und Stopp-Entitäten werden als Entwurf bearbeitet: „Speichern“ prüft zuerst lokal (Klammergruppe, Java-Regex, Typ) und dann den ganzen Entwurf in der temporären Policy `CTXS_TEST_EXTRACT`, führt danach `REMOVE_*`, ein `COMPILE` für frei werdende IDs, `ADD_*` und `COMPILE` aus und lädt die Policy probehalber; Reiter Regeln mit Formular und Regel-XML, Mustern (Schiffsname, Entfernung, Datum, Funkrufzeichen, Windstärke, E-Mail, Ziel, eingebetteter Typ) und Syntaxhilfe; Reiter Stopp-Entitäten (auch viele auf einmal, ohne Name = ganzer Typ). Reiter Wörterbuch: Liste „Begriff → Typ“, aus Oracle-XML oder Textzeilen, „In Oracle laden“ ersetzt das Wörterbuch (Löschen, Import, `COMPILE`, Probe) und schreibt eine Kopie nach `~/.ctxstudio/woerterbuch/SCHEMA.POLICY.xml`, weil Oracle es nicht auslesen lässt; danach zählt eine Probe nach, wie viele Paare `EXTRACT` wiederfindet. Reiter Test: eigener Text oder Dokument einer Quelle, Stand „Gespeichert“ oder „Entwurf“ (temporäre Policy), Treffer farbig im Text und als Tabelle mit Herkunft (Regel n, Wörterbuch, Oracle-Regel/-Wörterbuch).
  - An der DB geprüft (21.3): Der erste Klammerausdruck ist die Entität, eine Regel ohne Klammer findet nie etwas; Regeln unterscheiden Groß-/Kleinschreibung, Wörterbuch-Begriffe nicht. Ein falscher Ausdruck (z. B. `((Sturm`) wird von `ADD_EXTRACT_RULE` und `COMPILE` angenommen, danach scheitert jeder Aufruf, der die Regeln lädt (EXTRACT, ADD_*, IMPORT_DICTIONARY), mit DRG-13735 – deshalb die Prüfung im Studio und in `CTXS_TEST_EXTRACT`. Entfernen und wieder Anlegen derselben Regel-ID braucht ein `COMPILE` dazwischen (sonst ORA-00001). Regeln mit `language="german"` greifen nur bei EXTRACT mit `german`; Oracles eigene Regeln und Wörterbuch gibt es nur für `english`. Satzgrenzen zählen: „3. Mai“ oder „5 s.“ am Satzende findet ein Muster über den Punkt nicht. Im EXTRACT-Ergebnis zählt `offset` Zeichen, `length` aber Bytes – markiert wird über den gefundenen Text (auch in D2 so korrigiert).
  - **IMPORT_DICTIONARY überliest Zeichen**: Oracle liest den CLOB in Stücken zu 270 Zeichen und rückt danach um die Byte-Länge des Stücks plus eins vor – hinter jedem Stück fällt ein Zeichen weg, bei Umlauten im Stück je Zusatzbyte eins mehr. Trifft das einen Eintrag, kommt DRG-13710 oder ein verstümmelter Begriff/Typ; jedes Wörterbuch über etwa 270 Zeichen war betroffen (vermessen mit Einzel-Einträgen an jeder Position und Stichproben bis 300 Einträge). Das Studio baut den Import deshalb aus reinem ASCII (Nicht-ASCII als `&#nnn;`, das Oracle korrekt auflöst) und legt an jede Bruchstelle Leerzeichen; ein Eintrag darf als XML höchstens 270 Zeichen lang sein (Typ höchstens 30 Byte, Begriff 512 Byte). Das Live-DDL-Skript zeigt diese Füllungen als `RPAD(' ', n)`. Mehrere Typen je Begriff und doppelte Begriffe funktionieren. Mit einem beschädigten Wörterbuch hing EXTRACT bei einem Versuch über neun Minuten – EXTRACT bricht im Studio deshalb nach 120 s ab.
- **Textanalyse (Stufe F2b1 – Sentiment: Erkennen und Test)**: zweite Gruppe „Sentiment“ im Baum mit dem Standard-Klassifizierer (`CTXSYS.DEFAULT_SENT_CLASSIFIER`) und den trainierten Klassifizierern. Oracle führt diese in keiner View; das Studio erkennt sie am internen Index `DR$<NAME>$RS` auf der gleichnamigen Tabelle, das SVM-Modell an `DRM$<object_id der Tabelle>` (`USER_MINING_MODELS`). Die internen `DR$…$RS`-Indizes erscheinen deshalb nicht mehr in Index-Manager, Dokumente, Query-Labor, Klassifikation, Stoplist-, Section-Group-, MULTI_LEXER- und Thesaurus-Listen. Löschen über `CTX_CLS.SA_DROP_MODEL` und danach gezieltes `PURGE` der Reste im Papierkorb (SA_DROP_MODEL löscht ohne PURGE). Reiter Test: Quelle, höchstens N Dokumente, Filter (WHERE auf Alias d), Thema, Neutral-Band; Tabelle mit Schlüssel, Vorschau, „bewertet als“, Stimmungsbalken und Einordnung, Zusammenfassung mit Verteilung, Mittelwert und Sprachen; Doppelklick öffnet das Dokument im Modul Dokumente.
  - An der DB geprüft (21.3, Prüfungen 1–7, Testdaten `CTXS_PRUEF_SA*`): Der Standard-Klassifizierer erkennt die Sprache nur in einer frischen Sitzung je Dokument. Fast jede AUTO_LEXER-Aktion – Thema, `CTX_DOC.SENTIMENT`, `POLICY_*`, `CONTAINS`, `SNIPPET`, `MARKUP`, Index anlegen – legt die ganze Sitzung (nicht nur den Index) auf die gerade eingestellte `NLS_LANGUAGE` fest; danach rechnet jede Gesamtbewertung in dieser Sprache, ein englisches Dokument in einer deutschen Sitzung bekommt 0. Das war die Ursache der „immer 0“-Werte aus D2. Nicht festlegend: trainierte Klassifizierer und `TOKENS`; `DBMS_SESSION.RESET_PACKAGE`/`REINITIALIZE` heben es nicht auf, nur eine neue Sitzung; die letzte Festlegung gilt.
  - Deshalb erkennt das Studio die Sprache jedes Dokuments (`POLICY_LANGUAGES` auf den ersten 4000 Zeichen des Klartexts, mit dem Index selbst als Policy – eine frisch angelegte AUTO_LEXER-Policy lädt beim ersten Aufruf das Lexikon und kostete 8,5 s je Lauf, der Index 20 ms) und legt sie je Sprachgruppe fest: `NLS_LANGUAGE` setzen, ein Aufruf mit Dummy-Thema, bewerten, `NLS_LANGUAGE`/`NLS_DATE_LANGUAGE`/`NLS_SORT` zurück (~2 ms je Festlegung; geprüft 24/24 für Englisch und Deutsch, auch auf einem zweiten Index). Themen rechnen in der aktuellen `NLS_LANGUAGE`, auch das ist so abgedeckt. Andere Sprachen werden ebenso festgelegt, sind aber als „ungeprüft“ markiert. Live-SQL zeigt dasselbe Verfahren je Dokument.
  - Trainierte Klassifizierer hängen weder von NLS noch von der Sitzungssprache noch vom bewerteten Index ab. Labels: NUMBER 1 = positiv, 2 = negativ, 0 = neutral (wird angenommen und verschiebt die Werte leicht); −1/3 → DRG-50505, Text → DRG-50504, nur eine Klasse oder 1/0 → kein Fehler, aber unbrauchbares Modell; vorhandener Name → ORA-00955 (der alte bleibt heil).
- **Textanalyse (Stufe F2b2 – Sentiment: Labels, Training, Auswertung)**: drei weitere Reiter neben Test, alle mit derselben Auswahl aus Quelle (CONTEXT-Index), Label-Tabelle, Dokument- und Labelspalte und der Verteilung darunter (positiv/negativ/neutral). Die Zuordnung Quelle → Label-Tabelle und die Daten jedes trainierten Klassifizierers (Quelle, Labels, Holdout, Neutrale, Preference, Zählung) liegen in `~/.ctxstudio/sentiment.properties`; beim Wählen eines Klassifizierers stellen Training und Auswertung seine Quelle und Labels wieder ein.
  - **Labels**: „Neu …“ legt eine Label-Tabelle an (Vorschlag `<BASISTABELLE>_SA_LBL`: `DOC_ID` im Typ des Index-Schlüssels als Primärschlüssel, `LABEL NUMBER(1)` mit CHECK 0/1/2, `GEAENDERT`). Liste der Dokumente (alle, ohne Label, je Label; höchstens N; Filter auf Alias d) mit Vorschau, Label und auf Wunsch einem Vorschlag des gewählten Klassifizierers; Tasten 1/2/0 setzen das Label der markierten Zeilen, Entf nimmt es weg. Änderungen bleiben Entwurf, bis „Speichern“ sie in einer Transaktion schreibt (MERGE/DELETE); „Übernehmen“ macht aus Vorschlägen Labels, „Aus Spalte …“ übersetzt die Werte einer Spalte der Basistabelle (z. B. `positiv` → 1) mit einer Zuordnung je Wert. Die Knopfleiste bricht um, statt Knöpfe abzuschneiden.
  - **Training**: neuer Name oder „Neu trainieren und ersetzen“ für den links gewählten Klassifizierer; Holdout (Standard 20 %, über `ORA_HASH` des Schlüssels, reproduzierbar) und Neutrale (Standard draußen) werden über die temporäre View `CTXS_TEST_SA_TRAIN_V` umgesetzt, die danach wieder verschwindet; optional eine SENTIMENT_CLASSIFIER-Preference. Die Prüfliste sperrt bei Schlüssel oder Labelspalte nicht NUMBER, fehlender Klasse, belegtem oder ungültigem Namen und warnt bei Namen über 24 Byte, unausgewogenen Klassen (außerhalb 40–60 %), weniger als 10 je Klasse, AUTO_LEXER-Quelle, Waisen, Mehrfach-Labels und fast leerem Holdout. Ersetzen trainiert erst unter `CTXS_TEST_SA_NEU`, löscht dann das Original (`SA_DROP_MODEL` und Papierkorb) und trainiert unter dem alten Namen neu, zuletzt verschwindet der Testname; scheitert das zweite Training, bleibt `CTXS_TEST_SA_NEU` als Ersatz stehen. Scheitert ein neues Training, wird sein Rest entfernt. Danach geht es direkt zur Auswertung.
  - **Auswertung**: Teil Holdout (nicht trainiert), Trainingsteil oder alle gelabelten, Neutral-Band (Wert über +Band → positiv, unter −Band → negativ, sonst neutral; Verschieben rechnet ohne neuen DB-Aufruf neu), neutrale Labels wahlweise mit; optional derselbe Lauf mit dem Standard-Klassifizierer zum Vergleich (braucht eine AUTO_LEXER-Quelle). Kennzahlen Treffer, F1 positiv/negativ mit Precision/Recall und Vergleich, Verwechslungsmatrix (Klick filtert die Liste), Histogramm der Werte nach Soll-Label mit Band und Tabelle (Doppelklick öffnet das Dokument). Ist der Reiter niedrig, scrollt er als Ganzes.
  - An der DB geprüft (21.3): `SA_TRAIN_MODEL` verlangt einen NUMBER-Schlüssel – mit einer VARCHAR2-Schlüsselspalte scheitert es mit DRG-50504 („Ungültiger Spaltendatentyp für document-Tabelle“). Im Test mit einer Label-Tabelle, die „Aus Spalte“ STIMMUNG gefüllt wurde (17 positiv, 17 negativ, 5 neutral), traf der trainierte Klassifizierer auf allen 34 Dokumenten 94 % (F1 je 0,94), der Standard-Klassifizierer auf dem AUTO_LEXER-Index ebenfalls 94 %; im Holdout (4 Dokumente) waren nur 2 richtig – eines der falschen ist deutsch, trainiert wurde überwiegend mit englischen Texten; Ersetzen ließ weder Testname, View, altes Modell noch Papierkorb-Reste zurück.

</details>

<details>
<summary><img src="docs/bilder/glyphs/dashboard.png" width="20" align="top"> <b>Dashboard (Stufen G0–G2a)</b></summary>

- **Dashboard (Stufe G1 – Übersicht)**: Zustand aller Indizes auf einen Blick. Kennzahlen (Indizes, lebende Dokumente und gelöschte, die bis zum Optimieren im Index stehen, Gesamtgröße, Pending, Fehler der letzten 7 Tage, „Pflege empfohlen“); **Größe je Index** als gestapelte Balken aus `CTX_REPORT.INDEX_SIZE` (XML), aufgeteilt in Token-Daten (\$I mit LOB), Token-Index (\$X), DocID-Zuordnung (\$K/\$R) und Verwaltung (\$N, \$U, \$B, \$C, \$Q, \$G …) – lädt nach der Übersicht im Hintergrund; **Pflegezustand**: Garbage-Anteil (\$N-Zeilen gegen DocIDs) und geschätzte Fragmentierung (1 − Tokens/\$I-Zeilen, je Partition; CONTEXT2 zählt \$G mit) mit den Schwellen 10 % und 20 %; **Fehler je Tag** aus `CTX_USER_INDEX_ERRORS` über 7/30/90 Tage, je Index gestapelt – ein Klick auf eine Säule listet die Fehler des Tages, ein Doppelklick öffnet den Index im Index-Manager (Reiter Fehler); **Tabelle mit Ampel** (rot: Fehler in 7 Tagen oder Status; gelb: Pending, Garbage ab 10 %, Fragmentierung ab 20 %) mit Hinweis in Worten; ein Klick auf einen Balken wählt den Index in der Tabelle und umgekehrt, Doppelklick öffnet den Index im Reiter Index. CTXCAT hat ein \$I ohne TOKEN_TEXT – dort nur Zeilen, keine Fragmentierung; die Dokumente zählen dort aus `COUNT(DISTINCT DR$ROWID)` im \$I, weil Oracle `IDX_DOCID_COUNT` bei CTXCAT nicht nachführt (bleibt beim Stand des CREATE INDEX – SEEWETTER_CAT_IX: 10 statt 30). Gezählt wird in `CtxIndexDao.listIndexes` (Start, Index-Manager, Übersicht, alle Indexlisten) und im Reiter Index (`CtxIndexDetailDao`).
- **Dashboard (Stufe G2a – Reiter Index)**: ein Index im Detail, nur lesend. Kopfzeile mit Index, Typ, Tabelle.Spalte, Lexer, Sektionsgruppe, Sync, Status; Auswahl von Index und Partition, **Messen** (alles neu, `INDEX_STATS` auch bei großen Indizes) und **Index-Manager**. Kennzahlen: lebende und gelöschte Dokumente, Tokens, \$I-Zeilen gegen optimal, Fragmentierung (Oracles Schätzung aus `INDEX_STATS`, sonst aus \$I), Garbage samt geschätzter Größe, Belegung (`INDEX_SIZE`, je Partition). **Top-Tokens** direkt aus \$I (bei CONTEXT2 mit \$G): sortiert nach Dokumenten (Summe TOKEN_COUNT, gelöschte bis zum Optimieren mit), \$I-Zeilen oder Größe von TOKEN_INFO, Filter nach Typ, 20/50/100, Suche am Wortanfang oder mit Muster. **Token-Typen** mit Bedeutung (Text, Zone, Präfix, Wortstamm, SDATA-Marker …; Tooltip nennt die Sektionen des Index) – Klick wählt den Typ für die Top-Tokens. **Fragmentierung** aus `INDEX_STATS` (XML, 20 Tokens je Liste) mit den am stärksten fragmentierten Tokens und „Optimieren …“ (öffnet den Dialog im Index-Manager). `INDEX_STATS` läuft beim Öffnen bis 100.000 \$I-Zeilen von selbst, darüber nur über Messen; es gibt ihn nur für CONTEXT/CONTEXT2 und bei Partitionen nur je Partition – „alle Partitionen“ zählt aus \$I. CTXCAT (DR\$TOKEN, eine Zeile je Token und Dokument) und CTXRULE-SVM (FEATURE_TEXT) zeigen Tokens und Typen ohne Fragmentierung. An der DB geprüft (G2, Prüfungen 5–7): Ein Fehler von `CTX_REPORT` stört weitere Aufrufe nicht; für einen ORA-20000 ohne Text gibt es einen zweiten Versuch.
  - An der DB geprüft (Stufe G0, 21.3, Testobjekte `CTXS_PRUEF_DB*`, Skripte unter `sql/g0_dashboard`): `INDEX_STATS` und `INDEX_SIZE` gibt es als XML (`STAT_STATISTIC NAME=…`, `STAT_TOKEN_LIST NAME=…`, `SIZE_OBJECT`); `INDEX_STATS` läuft nur auf CONTEXT (CTXCAT/CTXRULE: DRG-11119, CONTEXT2 bricht ohne Meldung ab), `INDEX_SIZE` und \$I überall. `INDEX_STATS`, \$I und `IDX_DOCID_COUNT` zählen gelöschte Dokumente bis zum Optimieren mit (Testindex: FAEHRE 31 statt 27 lebender). Die Belegung je Index über `USER_SEGMENTS` mit Unterabfragen kostete 7,3 s für 24 Indizes, eine Sammelabfrage 1,6 s, `INDEX_SIZE` je Index zusammen 0,47 s (mit Partitionen, gleiche Summe wie `USER_SEGMENTS`). Präfix-Tokens (Typ 6) können die Mehrheit stellen (ORT_DOSSIER_IX: 1795 von 2695) – Top-Listen gehören nach Typ gefiltert. `CTX_USER_INDEXES` kennt keinen Zeitpunkt des letzten Sync/Optimize, wohl aber `IDX_AUTO_OPT_*` und `IDX_QUERY_STATS_ENABLED`. Ein CTXRULE-Index mit falschen Regeln wird angelegt und protokolliert je Regel DRG-11301/DRG-50901 mit Zeitstempel.
  - Query-Log und Query-Statistik (Grundlage für G3): `CTX_OUTPUT.ENABLE_QUERY_STATS` darf der Eigentümer aufrufen (zweiter Aufruf: DRG-52301); die geschätzten Auswertungen von `INDEX_STATS` (`stat_type` EST_*) scheitern ohne Rechte auf `ctxsys.dr$freqtoks`/`dr$slowqrys` mit leerem ORA-20000 (Skript für den DBA: `05_rechte_als_dba.sql`). `CTX_REPORT.QUERY_LOG_SUMMARY` läuft entgegen der Doku auch ohne CTXSYS, liest aber nur die Trace-Datei des Datenbank-Threads der eigenen Sitzung (Dateiname wird ignoriert) – eine neue Verbindung sieht die Abfragen der alten nicht.

</details>

<details>
<summary><img src="docs/bilder/glyphs/konsole.png" width="20" align="top"> <b>SQL-Konsole, Protokoll und Logdatei</b></summary>

- **SQL-Konsole**: Highlighting, Strg+Enter, DBMS_OUTPUT, CSV-Export, Oracle-Text-Vorlagen
- **Protokoll**: jedes Statement wird geloggt; „Session-Script“ exportiert alle verändernden Statements als SQL-Datei
- **Logdatei**: alles aus dem Protokoll zusätzlich in `logs/ctxstudio-JJJJ-MM-TT.log` (Arbeitsverzeichnis, Fallback `~/.ctxstudio/logs`), Fehler mit Stacktrace

</details>

## Aufbau

<details>
<summary><b>Pakete und Klassen</b></summary>

| Paket | Inhalt |
|---|---|
| `app` | `CtxStudio` (main), `MainFrame`, `StudioContext` (Sitzung, Async-Runner), `ConnectionBar`, `ProfileDialog`, `Forms`, `PlannedModule`, `DocumentOpener` (Modul-übergreifend: Dokument öffnen) |
| `dal` | `CtxSession` (eigener DB-Worker-Thread), `DriverLoader`, `ProfileStore`, `SqlLog` (Protokoll + Session-Script), `Jdbc`, `CtxIndexDao`, `CtxCatalogDao`, `CtxQueryDao`, `CtxSchedulerDao`, `SqlRunner`, `CtxDocDao` (CTX_DOC, Dokumentliste mit Status), `CtxAnalysisDao` (POLICY_*, CTX_ENTITY.EXTRACT), `CtxSentimentDao` (Sentiment: trainierte Klassifizierer erkennen/löschen, Bewerten mit festgelegter Sprache), `CtxSentimentTrainDao` (Sentiment: Label-Tabellen, Training mit Ersetzen, Auswertung), `CtxDashboardDao` (Dashboard: Zustand aller Indizes, INDEX_SIZE als XML, Fehler je Tag), `CtxIndexDetailDao` (Dashboard: ein Index – Top-Tokens und Typen aus \$I, INDEX_STATS als XML), `CtxThesDao` (CTX_THES: Laden, Thesaurus-/Begriffsoperationen, Expansion, Aufbau aus Aufrufen in Blöcken), `CtxClassifyDao` (CTXRULE-Klassifikatoren, Regeln als Transaktion mit Sync, MATCHES, POLICY_MARKUP, Auswertung, CTX_CLS.TRAIN und CLUSTERING), `CtxEntityDao` (CTX_ENTITY: Policies, Regeln, Stopp-Entitäten, Wörterbuch-Import mit Probe, Prüfung in `CTXS_TEST_EXTRACT`) |
| `model` | `ConnectionProfile`, `CtxIndexInfo`, `CtxIndexError`, `CtxPreference`, `IndexSpec` (DDL-Generator), `CtxObjectAttribute`, `PreferenceSpec`, `StopEntry`, `StoplistSpec`, `SectionEntry`, `SectionGroupSpec`, `SubLexerEntry`, `MultiLexerSpec` (DDL-Generatoren), `DocSource`, `DocRow` (Dokumente-Modul), `ThesModel` (Thesaurus mit Hierarchie, RT, Synonymringen, Übersetzungen; Parser für das Exportformat), `ThesOp` (eine Änderung = ein CTX_THES-Aufruf), `ThesDraft` (Entwurf mit Aufheben von Gegenänderungen), `ThesScript` (Thesaurus aus einem Modell als CTX_THES-Aufrufe – Import und Kopie), `RuleIndex` (Klassifikator mit Regeltabelle), `EvalReport` (Genauigkeit, Precision/Recall, Verwechslungsmatrix), `ClusterSet` (Cluster-Baum mit Dokumenten), Enums `CtxIndexType`, `OptimizeMode`, `SyncMode`, `EntityPolicy`, `EntityRule`, `StopEntity`, `EntityDictionary` (mit Import-Bausteinen), `EntityDraft`, `EntityHit`, `SentimentClassifier` (Textanalyse), `IndexHealth` (Dashboard: Kennzahlen und Ampel je Index), `IndexDetail` (Dashboard: ein Index mit Partitionen, Token-Tabellen, INDEX_STATS-Auszug), `TokenTypes` (Bedeutung der Token-Typen) |
| `ui` | F-Komponenten: `FStudioFrame`, `FTitleBar`, `FDialog`/`FDialogs`, `FNavRail`, `FButton` (+`FButtonVariant`), `FTextField`, `FPasswordField`, `FComboBox`(+UI, auch editierbar), `FSpinner` (Zahlenfeld), `FCheckBox`, `FRadioButton`, `FTable`(+`FTableStyler`), `FScrollPane`(+UI), `FTabbedPaneUI`, `FSplitPane`, `FGlassPanel`, `FStatCard`, `FLiquidGauge`, `FBusyIndicator`, `FCodeEditor` (SQL-Highlighting), `FSentimentBarRenderer` (Stimmungsbalken −100 … +100), `FLogPanel`, Layouts `FColumnLayout` (Zeilen in aktueller Höhe), `FWrapLayout` (umbrechende Knopfleiste), `FScrollColumn` (nur senkrecht scrollen), Charts `FBarChart` (waagerecht, gestapelt oder gruppiert mit Schwellen), `FTrendChart` (Säulen über eine Zeitachse), `FChartLegend`, `FChartColors`, Renderer |
| `templates` | `Json` (Leser/Schreiber ohne Fremdbibliothek), `Template`, `TemplateEntry`, `TemplateStore` (~/.ctxstudio/templates), Werksvorlagen als Ressourcen unter `templates/builtin/` |
| `icons` | `FIcon`, `FIconPaint`, `FGlyph` (29 gemalte Glyphs, keine PNGs), `AppIcon` (Programmsymbol mit Goldkante) |
| `modules` | `home` (Start + Umgebungscheck), `index` (Index-Manager, Wizard, Optimize, Scheduler), `prefs` (Preferences-Baukasten: je Katalog-Klasse ein Editor über `CatalogEditor` – `PreferenceEditor`, `StoplistEditor`, `SectionGroupEditor`, `MultiLexerEditor`; gemeinsamer Dialog „Zu Index …“; Test-Werkbank), `query` (Query-Labor), `docs` (Dokumente: `DocumentsModule` mit je einem Reiter `TextTab`, `MarkupTab`, `HighlightTab`, `SnippetTab`, `TokensTab`, `AnalysisTab`), `thes` (Thesaurus: `ThesaurusModule`, `TermCard`, `ExpansionTab`, `RelationDialog`, `NetworkTab` mit `TermNetwork` und `ForceLayout`, `ImportDialog`), `classify` (Klassifikation: `ClassifyModule` mit den Reitern `RulesTab`, `MatchesTab`, `EvalTab` mit `ConfusionMatrix` und `KpiStrip`, `TrainTab`, `ClusterTab` mit `ClusterMap`; `CategoryNamesDialog`, `ClassifySettings`), `console` (SQL-Konsole), `text` (Textanalyse: `TextAnalysisModule`, Reiter `EntityRulesTab`, `StopEntitiesTab`, `DictionaryTab`, `EntityTestTab` auf `EntityTab`; Sentiment: Reiter `SentimentLabelsTab`, `SentimentTrainTab`, `SentimentEvalTab` mit `SentimentHistogram`, `SentimentTestTab` auf `SentimentTab`; `LabelSourcePanel`, `SentimentSettings`; `ConfusionMatrix` und `KpiStrip` aus `classify` mitbenutzt), `dash` (Dashboard: `DashboardModule` mit den Reitern Übersicht und `IndexDetailPanel`) |

</details>

---

<p align="center">
  <img src="docs/bilder/icon.png" width="48" alt=""><br>
  <sub>CTX Studio Deluxe · Paket <code>com.dan.ctxstudio</code> · Swing im F-Style (Laboratory Dark) · gebaut mit NetBeans und Ant</sub>
</p>
