package com.dan.ctxstudio.model;

import java.util.List;

/**
 * Bedeutung der Token-Typen in $I. An der DB gesehen (G2, Prüfung 5): 0, 2, 4–9, 101–103, 604, 904.
 * Feld-Sektionen liegen bei 16–79, MDATA bei 400–499; 6xx und 9xx sind Präfixe und Wortstämme des
 * Typs xx. Die Nummern 101 ff. gehören zu SDATA-Sektionen (Marker DR$NULL/DR$NOTNULL) – welche Nummer zu
 * welcher Sektion gehört, verrät der Katalog nicht.
 */
public final class TokenTypes {

    private TokenTypes() { }

    /** Kurzname, z. B. „Text“, „Zone“, „Präfix · Attributwert“. */
    public static String name(int t) {
        switch (t) {
            case 0: return "Text";
            case 1: return "Thema";
            case 2: return "Zone";
            case 4: return "Attributwert";
            case 5: return "Attribut";
            case 6: return "Präfix";
            case 7: return "Pfad";
            case 8: return "Pfad-Attribut";
            case 9: return "Wortstamm";
            default:
        }
        if (t >= 16 && t <= 79) return "Feld";
        if (t >= 100 && t <= 199) return "SDATA-Marker";
        if (t >= 400 && t <= 499) return "MDATA";
        if (t >= 600 && t <= 699 && base(t - 600)) return "Präfix · " + name(t - 600);
        if (t >= 900 && t <= 999 && base(t - 900)) return "Wortstamm · " + name(t - 900);
        return "Typ " + t;
    }

    private static boolean base(int t) {
        return t == 4 || t == 8 || (t >= 16 && t <= 79);
    }

    /** Erklärung für den Tooltip; nennt bei Feld- und SDATA-Typen die Sektionen des Index. */
    public static String describe(int t, IndexDetail d) {
        switch (t) {
            case 0: return "Wörter des Textes – für normale CONTAINS-Abfragen";
            case 1: return "Themen (INDEX_THEMES des Lexers) – für ABOUT";
            case 2: return "Namen der Zonen-Sektionen – für WITHIN" + list(d, "ZONE");
            case 4: return "Wörter in Attributwerten – für WITHIN tag@attr";
            case 5: return "Namen der Attribut-Sektionen";
            case 6: return "Präfixe der Wörter (Wordlist PREFIX_INDEX) – beschleunigen Abfragen mit %";
            case 7: return "Pfad-Sektionen (PATH_SECTION_GROUP) – für INPATH und HASPATH";
            case 8: return "Attribute in Pfad-Sektionen";
            case 9: return "Wortstämme (Wordlist INDEX_STEMS) – für $-Abfragen";
            default:
        }
        if (t >= 16 && t <= 79) return "Wörter einer Feld-Sektion" + list(d, "FIELD");
        if (t >= 100 && t <= 199) {
            return "Marker DR$NULL/DR$NOTNULL einer SDATA-Sektion – die Zuordnung der Nummer zur Sektion steht nicht im Katalog"
                    + list(d, "SDATA");
        }
        if (t >= 400 && t <= 499) return "Werte einer MDATA-Sektion" + list(d, "MDATA");
        if (t >= 600 && t <= 699 && base(t - 600)) return "Präfixe zu Typ " + (t - 600) + " (" + name(t - 600) + ")";
        if (t >= 900 && t <= 999 && base(t - 900)) return "Wortstämme zu Typ " + (t - 900) + " (" + name(t - 900) + ")";
        return "Bedeutung nicht bekannt";
    }

    private static String list(IndexDetail d, String type) {
        if (d == null) return "";
        List<String> n = d.sectionNames(type);
        return n.isEmpty() ? "" : " · Sektionen: " + String.join(", ", n);
    }

    /** „0 Text“ – für Auswahllisten. */
    public static String label(int t) {
        return t + " " + name(t);
    }
}
