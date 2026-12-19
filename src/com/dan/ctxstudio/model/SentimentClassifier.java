package com.dan.ctxstudio.model;

/**
 * Sentiment-Klassifizierer: Oracles Standard-Klassifizierer oder ein mit CTX_CLS.SA_TRAIN_MODEL trainierter.
 * <p>
 * Oracle führt trainierte Klassifizierer in keiner View. An der DB beobachtet (21.3, Stufe F2b): ein Klassifizierer
 * besteht aus einer Tabelle mit seinem Namen, einem Oracle-Text-Index {@code DR$<NAME>$RS} und einem SVM-Mining-Modell
 * {@code DRM$<object_id der Tabelle>} mit rund 20 {@code DM$}-Objekten. {@code SA_DROP_MODEL} entfernt alles (ohne PURGE).
 */
public class SentimentClassifier {

    /** Oracles Standard-Klassifizierer (CTXSYS.DEFAULT_SENT_CLASSIFIER) – braucht einen Index mit AUTO_LEXER. */
    public static final SentimentClassifier STANDARD = new SentimentClassifier(null);

    /** Name für {@code clsfier_name} (zugleich Tabellenname); null beim Standard. */
    public final String name;
    /** Interner Index {@code DR$<NAME>$RS}. */
    public String rsIndex;
    /** Lexer des internen Index (der des Trainingsindex). */
    public String lexer;
    /** Mining-Modell {@code DRM$…}, null wenn keins zugeordnet werden konnte. */
    public String model;
    /** Anlagedatum der Tabelle (JJJJ-MM-TT HH24:MI). */
    public String created;

    public SentimentClassifier(String name) {
        this.name = name;
    }

    public boolean standard() {
        return name == null;
    }

    public String label() {
        return standard() ? "Standard (CTXSYS)" : name;
    }

    /** Kurzbeschreibung für Liste und Kopfzeile. */
    public String summary() {
        if (standard()) return "AUTO_LEXER-Index, Sprache je Dokument";
        StringBuilder b = new StringBuilder();
        if (lexer != null) b.append(lexer);
        if (created != null) b.append(b.length() > 0 ? " · " : "").append(created);
        if (model == null) b.append(b.length() > 0 ? " · " : "").append("Modell nicht zugeordnet");
        return b.toString();
    }

    @Override
    public String toString() {
        return label();
    }
}
