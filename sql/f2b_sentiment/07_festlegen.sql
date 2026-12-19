-- =====================================================================
-- CTX Studio Deluxe - Stufe F2b (Sentiment), Prüfung 7
-- Gezieltes Festlegen der Sprache - und wer sie sonst noch festlegt
-- ---------------------------------------------------------------------
-- FRISCHE SITZUNG nötig. In SQL*Plus: 00d_festlegen_sqlplus.sql.
-- Festlegen = NLS_LANGUAGE setzen, ein Aufruf mit Thema auf dem Index,
-- NLS_LANGUAGE zurück; danach Gesamtbewertung in der Sitzungssprache.
--   L0      frische Sitzung, ohne Festlegen
--   M1-M3   Methode auf dem Haupt-Index: je Dokument mit Dummy-Thema,
--           je Dokument mit echtem Thema (ferry/Fähre), je Sprachgruppe
--   A1-A10  Lauf vorher (Sprache bewusst auf die andere festgelegt),
--           Aktion in der Sitzungssprache, Lauf nachher:
--           POLICY_LANGUAGES deutsch/englisch, POS+NP, STEMS, trainierter
--           Klassifizierer, CONTAINS, SNIPPET, MARKUP, TOKENS, Index anlegen
--   W1, W2  gilt die festgelegte Sprache je Index oder für die Sitzung?
--   M4, M5  Methode auf dem zweiten Index und zum Schluss noch einmal
-- "beide Sprachen" = jedes Dokument richtig, "alles englisch/deutsch" =
-- alle Dokumente in dieser Sprache bewertet.
-- Legt vorübergehend CTXS_PRUEF_SA_W (+ Index) an und entfernt sie wieder.
-- Dauer etwa 1-2 Minuten. Ergebnis: SELECT unter dem Block bzw.
-- logs\ctx_f2b_pruef5.txt
-- =====================================================================

DECLARE
  TYPE t_num IS TABLE OF NUMBER INDEX BY PLS_INTEGER;
  TYPE t_txt IS TABLE OF VARCHAR2(30) INDEX BY PLS_INTEGER;
  TYPE t_ids IS TABLE OF NUMBER;
  c_a       CONSTANT VARCHAR2(30)  := 'CTXS_PRUEF_SA_IX';
  c_w       CONSTANT VARCHAR2(30)  := 'CTXS_PRUEF_SA_W_IX';
  c_dummy   CONSTANT VARCHAR2(30)  := 'zzqxpin';
  c_de_text CONSTANT VARCHAR2(400) := UNISTR('Der Leuchtturmw\00E4rter beobachtete den schweren Sturm \00FCber der Nordsee, '
                                         || 'w\00E4hrend die Fischkutter in den Hafen von Husum einliefen.');
  c_en_text CONSTANT VARCHAR2(400) := 'The lighthouse keeper watched the heavy storm over the North Sea '
                                   || 'while the fishing boats entered the harbour.';
  soll      t_num;
  rid_a     t_txt;
  rid_w     t_txt;
  folge     t_ids := t_ids(101, 201, 102, 202, 103, 203, 104, 204, 105, 201, 106, 202,
                           107, 203, 108, 204, 109, 201, 110, 202, 111, 203, 112, 204);
  zn        NUMBER := 7000;
  orig_lang VARCHAR2(64);
  -- ------------------------------------------------------------ Hilfen
  PROCEDURE p(x VARCHAR2) IS
  BEGIN
    zn := zn + 1;
    INSERT INTO ctxs_pruef_out (n, txt) VALUES (zn, SUBSTR(x, 1, 4000));
  END;
  FUNCTION fehler(x VARCHAR2) RETURN VARCHAR2 IS
  BEGIN
    RETURN SUBSTR(REPLACE(REPLACE(x, CHR(13)), CHR(10), ' '), 1, 600);
  END;
  FUNCTION sek(t NUMBER) RETURN VARCHAR2 IS
  BEGIN
    RETURN TO_CHAR(ROUND((dbms_utility.get_time - t) / 100, 2)) || 's';
  END;
  PROCEDURE still(stmt VARCHAR2) IS
  BEGIN
    EXECUTE IMMEDIATE stmt;
  EXCEPTION WHEN OTHERS THEN NULL;
  END;
  FUNCTION deutsch(id NUMBER) RETURN BOOLEAN IS
  BEGIN
    RETURN id >= 200;
  END;
  PROCEDURE sprache(x VARCHAR2) IS
  BEGIN
    EXECUTE IMMEDIATE 'ALTER SESSION SET NLS_LANGUAGE = ''' || x || '''';
  END;
  FUNCTION rid_von(p_index VARCHAR2, id NUMBER) RETURN VARCHAR2 IS
  BEGIN
    IF p_index = c_w THEN
      RETURN rid_w(id);
    END IF;
    RETURN rid_a(id);
  END;
  FUNCTION senti(p_index VARCHAR2, p_key VARCHAR2, p_topic VARCHAR2, p_klass VARCHAR2) RETURN NUMBER IS
    v NUMBER;
  BEGIN
    EXECUTE IMMEDIATE 'BEGIN :v := ctx_doc.sentiment_aggregate(index_name => :i, textkey => :k, '
                   || 'topic => :t, clsfier_name => :c); END;'
      USING OUT v, IN p_index, IN p_key, IN p_topic, IN p_klass;
    RETURN v;
  END;
  -- ------------------------------------------------------------ Festlegen, Lauf
  -- Sprache festlegen: NLS setzen, ein Aufruf mit Thema, NLS zurück
  PROCEDURE festlegen(p_index VARCHAR2, p_sprache VARCHAR2, p_topic VARCHAR2 DEFAULT 'ferry',
                      p_id NUMBER DEFAULT 101) IS
    v NUMBER;
  BEGIN
    sprache(p_sprache);
    ctx_doc.set_key_type('ROWID');
    v := senti(p_index, rid_von(p_index, p_id), p_topic, NULL);
    sprache(orig_lang);
  EXCEPTION WHEN OTHERS THEN
    sprache(orig_lang);
    RAISE;
  END;
  PROCEDURE ausgabe(p_was VARCHAR2, w t_num, f VARCHAR2, t NUMBER) IS
    id    NUMBER;
    s     VARCHAR2(3000);
    ok_en PLS_INTEGER := 0;
    ok_de PLS_INTEGER := 0;
  BEGIN
    FOR i IN 1 .. folge.COUNT LOOP
      id := folge(i);
      IF NOT w.EXISTS(i) THEN
        s := s || ' ' || id || '=ERR';
      ELSIF w(i) = soll(id) THEN
        IF deutsch(id) THEN ok_de := ok_de + 1; ELSE ok_en := ok_en + 1; END IF;
        s := s || ' ' || id || '=' || TO_CHAR(w(i));
      ELSE
        s := s || ' ' || id || '=' || NVL(TO_CHAR(w(i)), 'null') || '!';
      END IF;
    END LOOP;
    p(RPAD(p_was, GREATEST(56, LENGTH(p_was))) || ' | richtig ' || (ok_en + ok_de)
      || '/24 (en ' || ok_en || '/12, de ' || ok_de || '/12)'
      || CASE WHEN ok_en + ok_de = 24 THEN ' = beide Sprachen'
              WHEN ok_en = 12 AND ok_de = 0 THEN ' = alles englisch'
              WHEN ok_en = 0 AND ok_de = 12 THEN ' = alles deutsch'
              ELSE ' = gemischt' END
      || ' | ' || sek(t) || ' |' || s);
    IF f IS NOT NULL THEN
      p(RPAD(' ', 56) || ' | Fehler: ' || f);
    END IF;
  END;
  PROCEDURE lauf(p_was VARCHAR2, p_index VARCHAR2 DEFAULT c_a) IS
    w t_num;
    f VARCHAR2(600);
    t NUMBER := dbms_utility.get_time;
  BEGIN
    ctx_doc.set_key_type('ROWID');
    FOR i IN 1 .. folge.COUNT LOOP
      BEGIN
        w(i) := senti(p_index, rid_von(p_index, folge(i)), NULL, NULL);
      EXCEPTION WHEN OTHERS THEN
        IF f IS NULL THEN f := fehler(SQLERRM); END IF;
      END;
    END LOOP;
    ausgabe(p_was, w, f, t);
  END;
  -- p_art: DUMMY / ECHT = je Dokument festlegen, GRUPPE = je Sprachgruppe einmal
  PROCEDURE methode(p_was VARCHAR2, p_index VARCHAR2, p_art VARCHAR2) IS
    w  t_num;
    f  VARCHAR2(600);
    t  NUMBER := dbms_utility.get_time;
    id NUMBER;
    FUNCTION thema(x NUMBER) RETURN VARCHAR2 IS
    BEGIN
      IF p_art = 'ECHT' THEN
        RETURN CASE WHEN deutsch(x) THEN UNISTR('F\00E4hre') ELSE 'ferry' END;
      END IF;
      RETURN c_dummy;
    END;
  BEGIN
    IF p_art IN ('DUMMY', 'ECHT') THEN
      FOR i IN 1 .. folge.COUNT LOOP
        id := folge(i);
        BEGIN
          festlegen(p_index, CASE WHEN deutsch(id) THEN 'GERMAN' ELSE 'AMERICAN' END, thema(id), id);
          w(i) := senti(p_index, rid_von(p_index, id), NULL, NULL);
        EXCEPTION WHEN OTHERS THEN
          IF f IS NULL THEN f := fehler(SQLERRM); END IF;
        END;
      END LOOP;
    ELSE
      festlegen(p_index, 'AMERICAN', c_dummy, 101);
      FOR i IN 1 .. folge.COUNT LOOP
        IF NOT deutsch(folge(i)) THEN
          BEGIN
            w(i) := senti(p_index, rid_von(p_index, folge(i)), NULL, NULL);
          EXCEPTION WHEN OTHERS THEN
            IF f IS NULL THEN f := fehler(SQLERRM); END IF;
          END;
        END IF;
      END LOOP;
      festlegen(p_index, 'GERMAN', c_dummy, 201);
      FOR i IN 1 .. folge.COUNT LOOP
        IF deutsch(folge(i)) THEN
          BEGIN
            w(i) := senti(p_index, rid_von(p_index, folge(i)), NULL, NULL);
          EXCEPTION WHEN OTHERS THEN
            IF f IS NULL THEN f := fehler(SQLERRM); END IF;
          END;
        END IF;
      END LOOP;
    END IF;
    ausgabe(p_was, w, f, t);
  EXCEPTION WHEN OTHERS THEN
    p(p_was || ': ' || fehler(SQLERRM));
  END;
  -- ------------------------------------------------------------ Aktionen
  FUNCTION policy_anlegen RETURN VARCHAR2 IS
  BEGIN
    still(q'~BEGIN ctx_ddl.drop_policy('CTXS_PRUEF_SA_P7POL'); END;~');
    still(q'~BEGIN ctx_ddl.drop_preference('CTXS_PRUEF_SA_P7LEX'); END;~');
    ctx_ddl.create_preference('CTXS_PRUEF_SA_P7LEX', 'AUTO_LEXER');
    ctx_ddl.create_policy('CTXS_PRUEF_SA_P7POL', lexer => 'CTXS_PRUEF_SA_P7LEX');
    RETURN 'CTXS_PRUEF_SA_P7POL';
  END;
  PROCEDURE policy_weg IS
  BEGIN
    still(q'~BEGIN ctx_ddl.drop_policy('CTXS_PRUEF_SA_P7POL'); END;~');
    still(q'~BEGIN ctx_ddl.drop_preference('CTXS_PRUEF_SA_P7LEX'); END;~');
  END;
  FUNCTION aktion(a VARCHAR2) RETURN VARCHAR2 IS
    v   NUMBER;
    x   VARCHAR2(4000);
    pol VARCHAR2(30);
    c   SYS_REFCURSOR;
    id  NUMBER;
    r   VARCHAR2(30);
  BEGIN
    ctx_doc.set_key_type('ROWID');
    IF a IN ('pol_lang_de', 'pol_lang_en') THEN
      pol := policy_anlegen;
      EXECUTE IMMEDIATE 'DECLARE l ctx_doc.language_tab; BEGIN ctx_doc.policy_languages(:p, :d, l); '
                     || ':x := l(l.FIRST).language || ''='' || ROUND(l(l.FIRST).score, 2); END;'
        USING IN pol, IN CASE a WHEN 'pol_lang_de' THEN c_de_text ELSE c_en_text END, OUT x;
      policy_weg;
      RETURN 'erkannt ' || x;
    ELSIF a = 'pol_pos' THEN
      pol := policy_anlegen;
      EXECUTE IMMEDIATE 'DECLARE ps ctx_doc.part_of_speech_tab; np ctx_doc.noun_phrase_tab; '
                     || 'BEGIN ctx_doc.policy_part_of_speech(:p, :d, ps, NULL); '
                     || 'ctx_doc.policy_noun_phrases(:p2, :d2, np, NULL); '
                     || ':x := ps.COUNT || '' Woerter, '' || np.COUNT || '' Phrasenteile''; END;'
        USING IN pol, IN c_de_text, IN pol, IN c_de_text, OUT x;
      policy_weg;
      RETURN x;
    ELSIF a = 'pol_stem' THEN
      pol := policy_anlegen;
      EXECUTE IMMEDIATE 'DECLARE s ctx_doc.stem_group_tab; BEGIN ctx_doc.policy_stems(:p, :d, s, ''GERMAN''); '
                     || ':x := s.COUNT || '' Woerter''; END;'
        USING IN pol, IN c_de_text, OUT x;
      policy_weg;
      RETURN x;
    ELSIF a = 'trainiert' THEN
      v := senti(c_a, rid_a(101), NULL, 'CTXS_PRUEF_SA_DOKU');
      RETURN 'Dokument 101 mit CTXS_PRUEF_SA_DOKU = ' || v;
    ELSIF a = 'contains' THEN
      EXECUTE IMMEDIATE q'~SELECT COUNT(*) FROM ctxs_pruef_sa WHERE CONTAINS(text, 'ferry') > 0~' INTO v;
      RETURN v || ' Treffer';
    ELSIF a = 'snippet' THEN
      EXECUTE IMMEDIATE 'BEGIN :s := ctx_doc.snippet(:i, :k, :q); END;'
        USING OUT x, IN c_a, IN rid_a(101), IN 'ferry';
      RETURN SUBSTR(REPLACE(x, CHR(10), ' '), 1, 120);
    ELSIF a = 'markup' THEN
      EXECUTE IMMEDIATE 'DECLARE m CLOB; BEGIN ctx_doc.markup(:i, :k, :q, m); :n := DBMS_LOB.GETLENGTH(m); END;'
        USING IN c_a, IN rid_a(101), IN 'ferry', OUT v;
      RETURN 'Markup ' || v || ' Zeichen';
    ELSIF a = 'tokens' THEN
      EXECUTE IMMEDIATE 'DECLARE tk ctx_doc.token_tab; BEGIN ctx_doc.tokens(:i, :k, tk); :n := tk.COUNT; END;'
        USING IN c_a, IN rid_a(101), OUT v;
      RETURN v || ' Tokens';
    ELSIF a = 'index_anlegen' THEN
      still('DROP TABLE ctxs_pruef_sa_w PURGE');
      still(q'~BEGIN ctx_ddl.drop_preference('CTXS_PRUEF_SA_WLEX'); END;~');
      EXECUTE IMMEDIATE 'CREATE TABLE ctxs_pruef_sa_w AS SELECT * FROM ctxs_pruef_sa';
      ctx_ddl.create_preference('CTXS_PRUEF_SA_WLEX', 'AUTO_LEXER');
      EXECUTE IMMEDIATE q'~CREATE INDEX ctxs_pruef_sa_w_ix ON ctxs_pruef_sa_w (text)
                           INDEXTYPE IS ctxsys.context PARAMETERS ('LEXER ctxs_pruef_sa_wlex')~';
      ctx_ddl.drop_preference('CTXS_PRUEF_SA_WLEX');
      OPEN c FOR q'~SELECT id, ROWIDTOCHAR(ROWID) FROM ctxs_pruef_sa_w WHERE rolle = 'TEST'~';
      LOOP
        FETCH c INTO id, r;
        EXIT WHEN c%NOTFOUND;
        rid_w(id) := r;
      END LOOP;
      CLOSE c;
      RETURN 'CTXS_PRUEF_SA_W_IX angelegt, ' || rid_w.COUNT || ' Testdokumente';
    END IF;
    RETURN 'unbekannte Aktion ' || a;
  END;
  PROCEDURE test_aktion(p_was VARCHAR2, p_vorher VARCHAR2, p_aktion VARCHAR2) IS
    t NUMBER;
    x VARCHAR2(4000);
  BEGIN
    festlegen(c_a, p_vorher);
    lauf(p_was || ' - vorher (festgelegt ' || p_vorher || ')');
    t := dbms_utility.get_time;
    BEGIN
      x := aktion(p_aktion);
      p(RPAD('    Aktion ' || p_aktion || ' (Sitzung ' || orig_lang || ')', 56) || ' | ' || x || ' (' || sek(t) || ')');
    EXCEPTION WHEN OTHERS THEN
      p(RPAD('    Aktion ' || p_aktion, 56) || ' | Fehler: ' || fehler(SQLERRM));
      BEGIN sprache(orig_lang); EXCEPTION WHEN OTHERS THEN NULL; END;
      policy_weg;
    END;
    lauf(p_was || ' - nachher');
  EXCEPTION WHEN OTHERS THEN
    p(p_was || ': ' || fehler(SQLERRM));
  END;
BEGIN
  DELETE FROM ctxs_pruef_out WHERE n BETWEEN 7000 AND 7999;
  SELECT value INTO orig_lang FROM nls_session_parameters WHERE parameter = 'NLS_LANGUAGE';
  FOR r IN (SELECT id, ROWIDTOCHAR(ROWID) rr FROM ctxs_pruef_sa WHERE rolle = 'TEST') LOOP
    rid_a(r.id) := r.rr;
  END LOOP;
  -- Soll aus Prüfung 2 (englisch unter AMERICAN, deutsch unter GERMAN)
  soll(101) := 26;  soll(102) := 62;  soll(103) := 51;  soll(104) := 58;
  soll(105) := -41; soll(106) := -70; soll(107) := -75; soll(108) := -5;
  soll(109) := 25;  soll(110) := 26;  soll(111) := 28;  soll(112) := -44;
  soll(201) := 81;  soll(202) := -82; soll(203) := 63;  soll(204) := -100;
  still('DROP TABLE ctxs_pruef_sa_w PURGE');
  p('F2b Pruefung 7 - gezieltes Festlegen, ' || TO_CHAR(SYSDATE, 'YYYY-MM-DD HH24:MI:SS'));
  p('Sitzung: NLS_LANGUAGE=' || orig_lang || ', SID ' || SYS_CONTEXT('USERENV', 'SID'));
  -- noch kein Lexer- oder Sentiment-Aufruf bis hierher
  lauf('L0 frische Sitzung, ohne Festlegen');
  methode('M1 je Dokument festlegen, Dummy-Thema', c_a, 'DUMMY');
  methode('M2 je Dokument festlegen, echtes Thema', c_a, 'ECHT');
  methode('M3 je Sprachgruppe festlegen, Dummy-Thema', c_a, 'GRUPPE');
  lauf('L1 danach ohne Festlegen');
  test_aktion('A1 POLICY_LANGUAGES, deutscher Text', 'AMERICAN', 'pol_lang_de');
  test_aktion('A2 POLICY_LANGUAGES, englischer Text', 'GERMAN', 'pol_lang_en');
  test_aktion('A3 POLICY_PART_OF_SPEECH/NOUN_PHRASES', 'AMERICAN', 'pol_pos');
  test_aktion('A4 POLICY_STEMS (GERMAN)', 'AMERICAN', 'pol_stem');
  test_aktion('A5 trainierter Klassifizierer', 'AMERICAN', 'trainiert');
  test_aktion('A6 CONTAINS', 'AMERICAN', 'contains');
  test_aktion('A7 CTX_DOC.SNIPPET', 'AMERICAN', 'snippet');
  test_aktion('A8 CTX_DOC.MARKUP', 'AMERICAN', 'markup');
  test_aktion('A9 CTX_DOC.TOKENS', 'AMERICAN', 'tokens');
  test_aktion('A10 Index mit AUTO_LEXER anlegen', 'AMERICAN', 'index_anlegen');
  IF rid_w.COUNT > 0 THEN
    BEGIN
      festlegen(c_a, 'AMERICAN');
      p('--- Haupt-Index auf AMERICAN festgelegt');
      lauf('W1 zweiter Index', c_w);
      lauf('W1 Haupt-Index (Kontrolle)', c_a);
      festlegen(c_w, 'GERMAN', 'ferry', 101);
      p('--- zweiter Index auf GERMAN festgelegt');
      lauf('W2 Haupt-Index', c_a);
      lauf('W2 zweiter Index (Kontrolle)', c_w);
      methode('M4 zweiter Index, je Dokument, Dummy-Thema', c_w, 'DUMMY');
    EXCEPTION WHEN OTHERS THEN
      p('W: ' || fehler(SQLERRM));
    END;
  END IF;
  methode('M5 Haupt-Index zum Schluss, je Dokument', c_a, 'DUMMY');
  ctx_doc.set_key_type('ROWID');
  still('DROP TABLE ctxs_pruef_sa_w PURGE');
  policy_weg;
  sprache(orig_lang);
  p('fertig');
  COMMIT;
  dbms_output.put_line('Pruefung 7 fertig: ' || (zn - 7000) || ' Zeilen in CTXS_PRUEF_OUT (N ab 7001).');
EXCEPTION WHEN OTHERS THEN
  p('ABBRUCH: ' || fehler(SQLERRM) || ' ' || fehler(dbms_utility.format_error_backtrace));
  BEGIN sprache(orig_lang); EXCEPTION WHEN OTHERS THEN NULL; END;
  still('DROP TABLE ctxs_pruef_sa_w PURGE');
  policy_weg;
  COMMIT;
  RAISE;
END;
/

SELECT n, txt FROM ctxs_pruef_out WHERE n BETWEEN 7000 AND 7999 ORDER BY n;
