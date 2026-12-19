-- =====================================================================
-- CTX Studio Deluxe - Stufe F2b (Sentiment), Prüfung 6: ein Schritt
-- ---------------------------------------------------------------------
-- Wird von 00c_sprache_festgelegt_sqlplus.sql aufgerufen, nicht direkt.
-- Parameter: &1 = Aktion, &2 = Bezeichnung
--   beginn          Ausgabe leeren, Sitzung notieren
--   lauf            24 Gesamtbewertungen (abwechselnd en/de) gegen das Soll
--   test_<aktion>   Lauf vorher, Aktion, Lauf nachher
--                   thema_de / thema_en  Aufruf mit Thema unter GERMAN / AMERICAN
--                   pol_lang  POLICY_LANGUAGES (wie D2, deutscher Text)
--                   pol_pos   POLICY_PART_OF_SPEECH + POLICY_NOUN_PHRASES, language NULL
--                   pol_stem  POLICY_STEMS mit GERMAN
--                   trainiert trainierter Klassifizierer auf dem AUTO_LEXER-Index
--                   contains  CONTAINS auf dem AUTO_LEXER-Index
--                   snippet   CTX_DOC.SNIPPET auf dem AUTO_LEXER-Index
--   ende            Abschlusszeile
-- Ergebnisse in CTXS_PRUEF_OUT, N ab 6001.
-- =====================================================================

DECLARE
  c_aktion CONSTANT VARCHAR2(30)  := '&1';
  c_was    CONSTANT VARCHAR2(200) := '&2';
  c_ix     CONSTANT VARCHAR2(30)  := 'CTXS_PRUEF_SA_IX';
  c_de     CONSTANT VARCHAR2(400) := UNISTR('Der Leuchtturmw\00E4rter beobachtete den schweren Sturm \00FCber der Nordsee, '
                                        || 'w\00E4hrend die Fischkutter in den Hafen von Husum einliefen.');
  TYPE t_num IS TABLE OF NUMBER INDEX BY PLS_INTEGER;
  TYPE t_txt IS TABLE OF VARCHAR2(30) INDEX BY PLS_INTEGER;
  TYPE t_ids IS TABLE OF NUMBER;
  soll      t_num;
  rid       t_txt;
  folge     t_ids := t_ids(101, 201, 102, 202, 103, 203, 104, 204, 105, 201, 106, 202,
                           107, 203, 108, 204, 109, 201, 110, 202, 111, 203, 112, 204);
  zn        NUMBER;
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
  FUNCTION senti(p_index VARCHAR2, p_key VARCHAR2, p_topic VARCHAR2, p_klass VARCHAR2) RETURN NUMBER IS
    v NUMBER;
  BEGIN
    EXECUTE IMMEDIATE 'BEGIN :v := ctx_doc.sentiment_aggregate(index_name => :i, textkey => :k, '
                   || 'topic => :t, clsfier_name => :c); END;'
      USING OUT v, IN p_index, IN p_key, IN p_topic, IN p_klass;
    RETURN v;
  END;
  -- ------------------------------------------------------------ Lauf
  PROCEDURE lauf(p_was VARCHAR2) IS
    id    NUMBER;
    v     NUMBER;
    s     VARCHAR2(3000);
    f     VARCHAR2(600);
    ok_en PLS_INTEGER := 0;
    ok_de PLS_INTEGER := 0;
    t     NUMBER := dbms_utility.get_time;
  BEGIN
    ctx_doc.set_key_type('ROWID');
    FOR i IN 1 .. folge.COUNT LOOP
      id := folge(i);
      BEGIN
        v := senti(c_ix, rid(id), NULL, NULL);
        IF v = soll(id) THEN
          IF deutsch(id) THEN ok_de := ok_de + 1; ELSE ok_en := ok_en + 1; END IF;
          s := s || ' ' || id || '=' || TO_CHAR(v);
        ELSE
          s := s || ' ' || id || '=' || NVL(TO_CHAR(v), 'null') || '!';
        END IF;
      EXCEPTION WHEN OTHERS THEN
        IF f IS NULL THEN f := fehler(SQLERRM); END IF;
        s := s || ' ' || id || '=ERR';
      END;
    END LOOP;
    p(RPAD(p_was, 52) || ' | richtig ' || (ok_en + ok_de) || '/24 (en ' || ok_en || '/12, de ' || ok_de || '/12)'
      || CASE WHEN ok_en + ok_de = 24 THEN ' = beide Sprachen'
              WHEN ok_en = 12 AND ok_de = 0 THEN ' = alles englisch'
              WHEN ok_en = 0 AND ok_de = 12 THEN ' = alles deutsch'
              ELSE ' = gemischt' END
      || ' | ' || sek(t) || ' |' || s);
    IF f IS NOT NULL THEN
      p(RPAD(' ', 52) || ' | Fehler: ' || f);
    END IF;
  END;
  -- ------------------------------------------------------------ Aktionen
  FUNCTION policy_anlegen RETURN VARCHAR2 IS
  BEGIN
    still(q'~BEGIN ctx_ddl.drop_policy('CTXS_PRUEF_SA_P6POL'); END;~');
    still(q'~BEGIN ctx_ddl.drop_preference('CTXS_PRUEF_SA_P6LEX'); END;~');
    ctx_ddl.create_preference('CTXS_PRUEF_SA_P6LEX', 'AUTO_LEXER');
    ctx_ddl.create_policy('CTXS_PRUEF_SA_P6POL', lexer => 'CTXS_PRUEF_SA_P6LEX');
    RETURN 'CTXS_PRUEF_SA_P6POL';
  END;
  PROCEDURE policy_weg IS
  BEGIN
    still(q'~BEGIN ctx_ddl.drop_policy('CTXS_PRUEF_SA_P6POL'); END;~');
    still(q'~BEGIN ctx_ddl.drop_preference('CTXS_PRUEF_SA_P6LEX'); END;~');
  END;
  FUNCTION aktion(a VARCHAR2) RETURN VARCHAR2 IS
    v   NUMBER;
    x   VARCHAR2(4000);
    pol VARCHAR2(30);
  BEGIN
    IF a = 'thema_de' OR a = 'thema_en' THEN
      sprache(CASE a WHEN 'thema_de' THEN 'GERMAN' ELSE 'AMERICAN' END);
      ctx_doc.set_key_type('ROWID');
      v := senti(c_ix, rid(101), 'ferry', NULL);
      sprache(orig_lang);
      RETURN 'Dokument 101, Thema ferry = ' || v;
    ELSIF a = 'pol_lang' THEN
      pol := policy_anlegen;
      EXECUTE IMMEDIATE 'DECLARE l ctx_doc.language_tab; BEGIN ctx_doc.policy_languages(:p, :d, l); '
                     || ':x := l(l.FIRST).language || ''='' || ROUND(l(l.FIRST).score, 2); END;'
        USING IN pol, IN c_de, OUT x;
      policy_weg;
      RETURN 'erkannt ' || x;
    ELSIF a = 'pol_pos' THEN
      pol := policy_anlegen;
      EXECUTE IMMEDIATE 'DECLARE ps ctx_doc.part_of_speech_tab; np ctx_doc.noun_phrase_tab; '
                     || 'BEGIN ctx_doc.policy_part_of_speech(:p, :d, ps, NULL); '
                     || 'ctx_doc.policy_noun_phrases(:p2, :d2, np, NULL); :x := ps.COUNT || '' Woerter, '' || np.COUNT || '' Phrasenteile''; END;'
        USING IN pol, IN c_de, IN pol, IN c_de, OUT x;
      policy_weg;
      RETURN x;
    ELSIF a = 'pol_stem' THEN
      pol := policy_anlegen;
      EXECUTE IMMEDIATE 'DECLARE s ctx_doc.stem_group_tab; BEGIN ctx_doc.policy_stems(:p, :d, s, ''GERMAN''); '
                     || ':x := s.COUNT || '' Woerter''; END;'
        USING IN pol, IN c_de, OUT x;
      policy_weg;
      RETURN x;
    ELSIF a = 'trainiert' THEN
      ctx_doc.set_key_type('ROWID');
      v := senti(c_ix, rid(101), NULL, 'CTXS_PRUEF_SA_DOKU');
      RETURN 'Dokument 101 mit CTXS_PRUEF_SA_DOKU = ' || v;
    ELSIF a = 'contains' THEN
      EXECUTE IMMEDIATE q'~SELECT COUNT(*) FROM ctxs_pruef_sa WHERE CONTAINS(text, 'ferry') > 0~' INTO v;
      RETURN v || ' Treffer';
    ELSIF a = 'snippet' THEN
      ctx_doc.set_key_type('ROWID');
      EXECUTE IMMEDIATE 'BEGIN :s := ctx_doc.snippet(:i, :k, :q); END;'
        USING OUT x, IN c_ix, IN rid(101), IN 'ferry';
      RETURN SUBSTR(REPLACE(x, CHR(10), ' '), 1, 200);
    END IF;
    RETURN 'unbekannte Aktion ' || a;
  END;
BEGIN
  IF c_aktion = 'beginn' THEN
    DELETE FROM ctxs_pruef_out WHERE n BETWEEN 6000 AND 6999;
  END IF;
  SELECT NVL(MAX(n), 6000) INTO zn FROM ctxs_pruef_out WHERE n BETWEEN 6000 AND 6999;
  SELECT value INTO orig_lang FROM nls_session_parameters WHERE parameter = 'NLS_LANGUAGE';
  FOR r IN (SELECT id, ROWIDTOCHAR(ROWID) rr FROM ctxs_pruef_sa WHERE rolle = 'TEST') LOOP
    rid(r.id) := r.rr;
  END LOOP;
  -- Soll aus Prüfung 2 (englisch unter AMERICAN, deutsch unter GERMAN)
  soll(101) := 26;  soll(102) := 62;  soll(103) := 51;  soll(104) := 58;
  soll(105) := -41; soll(106) := -70; soll(107) := -75; soll(108) := -5;
  soll(109) := 25;  soll(110) := 26;  soll(111) := 28;  soll(112) := -44;
  soll(201) := 81;  soll(202) := -82; soll(203) := 63;  soll(204) := -100;
  IF c_aktion = 'beginn' THEN
    p('F2b Pruefung 6 - was legt die Sprache fest, was hebt es auf, ' || TO_CHAR(SYSDATE, 'YYYY-MM-DD HH24:MI:SS'));
    p('Sitzung: NLS_LANGUAGE=' || orig_lang || ', SID ' || SYS_CONTEXT('USERENV', 'SID'));
  ELSIF c_aktion = 'lauf' THEN
    lauf(c_was);
  ELSIF c_aktion = 'ende' THEN
    policy_weg;
    p('fertig');
  ELSIF c_aktion LIKE 'test\_%' ESCAPE '\' THEN
    lauf(c_was || ' - vorher');
    DECLARE
      t NUMBER := dbms_utility.get_time;
      x VARCHAR2(4000);
    BEGIN
      x := aktion(SUBSTR(c_aktion, 6));
      p(RPAD('    Aktion ' || SUBSTR(c_aktion, 6), 52) || ' | ' || x || ' (' || sek(t) || ')');
    EXCEPTION WHEN OTHERS THEN
      p(RPAD('    Aktion ' || SUBSTR(c_aktion, 6), 52) || ' | Fehler: ' || fehler(SQLERRM));
      BEGIN sprache(orig_lang); EXCEPTION WHEN OTHERS THEN NULL; END;
      policy_weg;
    END;
    lauf(c_was || ' - nachher');
  ELSIF c_aktion LIKE 'notiz%' THEN
    p('--- ' || c_was);
  END IF;
  COMMIT;
EXCEPTION WHEN OTHERS THEN
  BEGIN sprache(orig_lang); EXCEPTION WHEN OTHERS THEN NULL; END;
  p('ABBRUCH bei ' || c_aktion || ': ' || fehler(SQLERRM) || ' ' || fehler(dbms_utility.format_error_backtrace));
  COMMIT;
END;
/
