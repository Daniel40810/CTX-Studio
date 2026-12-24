# Erklärvideos zu CTX Studio

Baut die Videos in `docs/videos/`. Nichts davon gehört zum Programm; `build.xml` und das Studio kennen den Ordner nicht.

| Schritt | Datei | Ergebnis |
|---|---|---|
| 0 Mitschneiden | `mitschnitt.cmd` (Windows, Doppelklick, mit CTX_DEMO verbinden) | `daten/mitschnitt.jsonl` |
| | für E08 bis E10 danach `mitschnitt_staffel3.cmd`, ebenso | `daten/mitschnitt_staffel3.jsonl` |
| 1 Sprechen | `stimme.py e02` liest `e02_text.json` | `e02/ton/*.wav` (liegen bei) |
| 2 Filmen | `drehen.sh E02` startet `java/com/dan/ctxstudio/film/FilmE02.java` | `e02/platten/*.jpg`, `e02/aufnahme.json` |
| 3 Drehbuch | `e02.py` | wann welches Bild, Zeiger, Zoom, Untertitel; dazu der Text der Beschreibung |
| 4 Schneiden | `bauen.py e02 e02_ctx_query_labor` | beide MP4, mit und ohne Stimme |
| 5 Beschreiben | `beschreibung.py e02 NAME ../../docs/videos` | `NAME.txt`, Eintrag in `videos.json` |

| Folge | Name | Dauer |
|---|---|---|
| E01 Rundgang | `e01_ctx_rundgang` | 1:12 |
| E02 Suchen im Query-Labor | `e02_ctx_query_labor` | 1:05 |
| E03 Index anlegen | `e03_ctx_index_anlegen` | 1:07 |
| E04 Dokumente | `e04_ctx_dokumente` | 1:06 |
| E05 Preferences | `e05_ctx_preferences` | 1:09 |
| E06 Thesaurus | `e06_ctx_thesaurus` | 1:00 |
| E07 Index pflegen | `e07_ctx_index_pflegen` | 0:59 |
| E08 Klassifikation | `e08_ctx_klassifikation` | 1:11 |
| E09 Textanalyse | `e09_ctx_textanalyse` | 1:13 |
| E10 SQL-Konsole | `e10_ctx_sql_konsole` | 1:00 |

`stand.py e02 12.5` malt ein einzelnes Bild. Einen Abschnitt neu: `bauen.py e02 NAME 4`. Was die Drehbücher teilen, steht in `helfer.py`.

**Der Mitschnitt** ersetzt beim Filmen die Datenbank. `Mitschnitt.java` startet das Studio unverändert und hängt sich zwischen
Programm und JDBC-Treiber (`Aufnahme.java`): Jede Frage und jede Antwort steht danach als eine Zeile JSON in `daten/mitschnitt.jsonl`.
Nach dem Verbinden stellt er von selbst die Fragen aller Folgen und liest die Beispieltabellen, höchstens 500 Zeilen je Tabelle.
Aufgezeichnet wird nur bei CTX_DEMO und nie das Passwort. Er liest; geschrieben wird allein `CTXS_EXPLAIN`, wie bei jedem Explain.
Beim Filmen antwortet `Abspieler.java` aus dieser Datei. Fehlt dort eine Antwort, meldet der Dreh „NICHT IM MITSCHNITT“.
Der zweite Mitschnitt (`MitschnittStaffel3.java`) stellt nur die Fragen für Klassifikation, Textanalyse und SQL-Konsole und lässt den ersten
unberührt, damit sich E01 bis E07 unverändert neu drehen lassen. Welche Dateien eine Folge braucht, sagt ihre Methode `mitschnitte()`.
Er notiert auch, mit welchem Anteil die Stimmungs-Klassifizierer trainiert wurden; das steht nur in `~/.ctxstudio/sentiment.properties`.
Der Mitschnitt liest nur. Was im Film angelegt, gespeichert, optimiert oder geplant wird, geschieht in der Datenbank nicht: Die
Antworten danach setzen `Nachgestellt.java` und die Folge selbst aus aufgezeichneten zusammen, und jede Beschreibung sagt das unter
„Nachweise“ (E03, E05, E06, E07).

**Die Regie** (`Regie.java`) startet das Programm mit leeren Einstellungen und bedient es mit Maus und Tastatur. Ein Dreh dauert
rund eine halbe Minute.

**Umgebung:** `einrichten.sh` holt alles Nötige unter Ubuntu: JDK 21, Xvfb (`-screen 0 3072x1728x24`, Oberfläche mit
`uiScale=2`), ffmpeg, fluidsynth, die Schriften Inter und Selawik, die Python-Bibliotheken und im Ordner `FILM_MODELLE` die Stimme
und die Spracherkennung. CTX Studio malt mit Segoe UI; unter Ubuntu vertritt sie die maßgleiche Selawik unter diesem Namen.
Name der App, Musik und Klasse stehen in `reihe.json`.

**Rechte**
- **Musik:** Giacomo Puccini, Turandot, „Nessun dorma“ (1926). Gemeinfrei: Puccini † 1924, Textdichter Giuseppe Adami † 1946 und
  Renato Simoni † 1952. Noten gesetzt nach der Ausgabe für Gesang und Klavier, Ricordi 1926, Platte 120205
  ([IMSLP 13537](https://imslp.org/wiki/Special:ImagefromIndex/13537)), in `nessun_dorma.noten`; Klang MuseScore_General (MIT)
- **Texte und Daten im Bild:** Beispielschema CTX_DEMO
- **Stimme:** Thorsten (CC0)
