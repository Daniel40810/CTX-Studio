package com.dan.ctxstudio.model;

import java.util.Locale;
import java.util.Objects;

/**
 * Eine ausstehende Thesaurus-Änderung = genau ein CTX_THES-Aufruf. Der Entwurf ist eine Liste davon;
 * angewendet auf eine Kopie des Modells ergibt sie den Stand, den die Begriffskarte zeigt.
 */
public final class ThesOp {

    public enum Kind { CREATE_PHRASE, DROP_PHRASE, CREATE_RELATION, DROP_RELATION, SET_PT, DROP_PT, SET_SN, CREATE_TRANSLATION, DROP_TRANSLATION }

    public final Kind kind;
    public final String phrase;
    public final String rel;
    public final String target;
    public final String language;
    public final String text;

    private ThesOp(Kind kind, String phrase, String rel, String target, String language, String text) {
        this.kind = kind;
        this.phrase = phrase;
        this.rel = rel == null ? null : rel.toUpperCase(Locale.ROOT);
        this.target = target;
        this.language = language == null ? null : language.toUpperCase(Locale.ROOT);
        this.text = text;
    }

    public static ThesOp createPhrase(String p) { return new ThesOp(Kind.CREATE_PHRASE, p, null, null, null, null); }

    public static ThesOp dropPhrase(String p) { return new ThesOp(Kind.DROP_PHRASE, p, null, null, null, null); }

    public static ThesOp createRelation(String p, String rel, String target) { return new ThesOp(Kind.CREATE_RELATION, p, rel, target, null, null); }

    /** target null: alle Beziehungen dieser Art (nur für RT sinnvoll). */
    public static ThesOp dropRelation(String p, String rel, String target) { return new ThesOp(Kind.DROP_RELATION, p, rel, target, null, null); }

    public static ThesOp setPreferred(String p) { return new ThesOp(Kind.SET_PT, p, null, null, null, null); }

    public static ThesOp dropPreferred(String p) { return new ThesOp(Kind.DROP_PT, p, null, null, null, null); }

    public static ThesOp setScopeNote(String p, String text) { return new ThesOp(Kind.SET_SN, p, null, null, null, text); }

    public static ThesOp createTranslation(String p, String lang, String text) { return new ThesOp(Kind.CREATE_TRANSLATION, p, null, null, lang, text); }

    public static ThesOp dropTranslation(String p, String lang, String text) { return new ThesOp(Kind.DROP_TRANSLATION, p, null, null, lang, text); }

    // ================================================================== Wirkung auf das Modell

    public void applyTo(ThesModel m) {
        switch (kind) {
            case CREATE_PHRASE: m.ensure(phrase); break;
            case DROP_PHRASE: m.dropTerm(phrase); break;
            case CREATE_RELATION: {
                String k = ThesModel.kindOf(rel);
                if (k != null) {
                    if (rel.startsWith("BT")) m.addHier(target, phrase, k); else m.addHier(phrase, target, k);
                } else if ("RT".equals(rel)) {
                    m.addRelated(phrase, target);
                } else if ("SYN".equals(rel)) {
                    m.addSynonym(phrase, target);
                }
                break;
            }
            case DROP_RELATION: {
                String k = ThesModel.kindOf(rel);
                if (k != null) {
                    if (rel.startsWith("BT")) m.removeHier(target, phrase, k); else m.removeHier(phrase, target, k);
                } else if ("RT".equals(rel)) {
                    if (target == null) m.removeAllRelated(phrase); else m.removeRelated(phrase, target);
                } else if ("SYN".equals(rel)) {
                    m.leaveRing(phrase);
                }
                break;
            }
            case SET_PT: m.setPreferred(phrase); break;
            case DROP_PT: m.clearPreferred(phrase); break;
            case SET_SN: m.setScopeNote(phrase, text); break;
            case CREATE_TRANSLATION: m.addTranslation(phrase, language, text); break;
            case DROP_TRANSLATION: m.removeTranslation(phrase, language, text); break;
            default: break;
        }
    }

    // ================================================================== Aufheben von Gegenänderungen

    /**
     * Gleiche Identität = dieselbe Beziehung, egal aus welcher Richtung (A NT B ≙ B BT A, RT/SYN symmetrisch).
     * PT- und Scope-Note-Änderungen haben keine (sie werden nicht gegeneinander aufgehoben).
     */
    public String identity() {
        switch (kind) {
            case CREATE_RELATION:
            case DROP_RELATION: {
                if (target == null) return null;
                String k = ThesModel.kindOf(rel);
                if (k != null) {
                    boolean up = rel.startsWith("BT");
                    return "H|" + (up ? target : phrase) + "|" + (up ? phrase : target) + "|" + k;
                }
                String a = phrase.compareTo(target) <= 0 ? phrase : target;
                String b = a.equals(phrase) ? target : phrase;
                return ("RT".equals(rel) ? "R|" : "S|") + a + "|" + b;
            }
            case CREATE_TRANSLATION:
            case DROP_TRANSLATION:
                return "T|" + phrase + "|" + language + "|" + text;
            default:
                return null;
        }
    }

    public boolean isInverseOf(ThesOp o) {
        if (!Objects.equals(identity(), o.identity()) || identity() == null) return false;
        return (kind == Kind.CREATE_RELATION && o.kind == Kind.DROP_RELATION)
                || (kind == Kind.DROP_RELATION && o.kind == Kind.CREATE_RELATION)
                || (kind == Kind.CREATE_TRANSLATION && o.kind == Kind.DROP_TRANSLATION)
                || (kind == Kind.DROP_TRANSLATION && o.kind == Kind.CREATE_TRANSLATION);
    }

    public boolean references(String key) {
        return key.equals(phrase) || key.equals(target);
    }

    // ================================================================== DDL

    private static String lit(String s) {
        return s == null ? "NULL" : "'" + s.replace("'", "''") + "'";
    }

    /** Der CTX_THES-Aufruf ohne abschließendes Semikolon. */
    public String call(String thes) {
        String t = lit(thes);
        switch (kind) {
            case CREATE_PHRASE: return "ctx_thes.create_phrase(" + t + ", " + lit(phrase) + ")";
            case DROP_PHRASE: return "ctx_thes.drop_phrase(" + t + ", " + lit(phrase) + ")";
            case CREATE_RELATION: return "ctx_thes.create_relation(" + t + ", " + lit(phrase) + ", " + lit(rel) + ", " + lit(target) + ")";
            case DROP_RELATION:
                return "ctx_thes.drop_relation(" + t + ", " + lit(phrase) + ", " + lit(rel) + (target == null ? "" : ", " + lit(target)) + ")";
            case SET_PT: return "ctx_thes.alter_phrase(" + t + ", " + lit(phrase) + ", 'PT')";
            case DROP_PT: return "ctx_thes.drop_relation(" + t + ", " + lit(phrase) + ", 'PT')";
            case SET_SN: return "ctx_thes.alter_phrase(" + t + ", " + lit(phrase) + ", 'SN', " + lit(text) + ")";
            case CREATE_TRANSLATION:
                return "ctx_thes.create_translation(" + t + ", " + lit(phrase) + ", " + lit(language) + ", " + lit(text) + ")";
            case DROP_TRANSLATION:
                return "ctx_thes.drop_translation(" + t + ", " + lit(phrase) + ", " + lit(language) + ", " + lit(text) + ")";
            default: return "";
        }
    }

    private static String shortText(String s) {
        return s == null ? null : s.length() > 48 ? s.substring(0, 47) + "…" : s;
    }

    /** Kurzbeschreibung für Meldungen (lange Begriffe gekürzt). */
    public String describe() {
        String phrase = shortText(this.phrase), target = shortText(this.target), text = shortText(this.text);
        switch (kind) {
            case CREATE_PHRASE: return "Begriff " + phrase + " anlegen";
            case DROP_PHRASE: return "Begriff " + phrase + " löschen";
            case CREATE_RELATION: return phrase + " " + rel + " " + target + " anlegen";
            case DROP_RELATION: return phrase + " " + rel + (target == null ? " (alle)" : " " + target) + " entfernen";
            case SET_PT: return phrase + " als Vorzugsbegriff";
            case DROP_PT: return "Vorzugsbegriff " + phrase + " aufheben";
            case SET_SN: return "Scope Note von " + phrase + " setzen";
            case CREATE_TRANSLATION: return "Übersetzung " + language + " " + text + " für " + phrase;
            case DROP_TRANSLATION: return "Übersetzung " + language + " " + text + " von " + phrase + " entfernen";
            default: return kind.name();
        }
    }
}
