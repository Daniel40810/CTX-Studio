-- =====================================================================
-- CTX Studio Deluxe - Stufe F2b (Sentiment), Prüfung 2 von 4
-- Warum liefert der Standard-Klassifizierer immer 0?
-- ---------------------------------------------------------------------
-- Vorher: 01_testdaten_anlegen.sql, danach NEU VERBINDEN (frische Sitzung).
-- Grund: Falls Oracle das Sentiment-Modell beim ersten Aufruf je Sitzung
-- mit den NLS-Einstellungen lädt (vgl. KMEAN und das Komma), würde eine
-- schon benutzte Sitzung das Ergebnis verfälschen.
--
-- Geprüft wird ctx_doc.sentiment_aggregate OHNE eigenen Klassifizierer:
--   A0  Umgebung: Version, NLS, Index-Einstellungen, Klassifizierer in CTXSYS
--   A1  CTXS_PRUEF_SA_IX (AUTO_LEXER, gebaut in Prüfung 1) in drei
--       Sitzungs-Einstellungen: AMERICAN / eigene Sprache mit Punkt /
--       Original (Komma); dazu Thema "ferry", PRIMARY_KEY statt ROWID,
--       die Trainingsdokumente und CTX_DOC.SENTIMENT (Abschnitte)
--   A2  AUTO_LEXER-Index, gebaut in einer AMERICAN-Sitzung
--   A3  AUTO_LEXER mit Attribut LANGUAGE = ENGLISH
--   A4  AUTO_LEXER mit Sprachspalte (english/german)
--   A5  BASIC_LEXER (Kontrolle: DRG-11155 erwartet)
--   A6  Spracherkennung je Testdokument (POLICY_LANGUAGES)
--   A7  Wissensbasis vorhanden? (POLICY_THEMES)
-- Je Zeile: ok = Aufrufe ohne Fehler, <>0 = Werte ungleich 0,
-- richtig = positiv > 0 bzw. negativ < 0, avg+/avg- = Mittel je Gruppe,
-- dann je Dokument: +id positiv, -id negativ, o neutral, ~ gemischt.
--
-- Die Sitzung wird am Ende auf ihre ursprünglichen NLS-Werte zurückgesetzt.
-- c_reihenfolge = 'PUNKT_ZUERST' (Standard): der erste Sentiment-Aufruf
-- läuft in AMERICAN. Sind in diesem Lauf ALLE Einstellungen <> 0, bitte neu
-- verbinden und mit 'KOMMA_ZUERST' wiederholen - dann zeigt sich, ob die
-- Einstellung beim ersten Aufruf der Sitzung entscheidet.
--
-- Dauer: etwa 1-2 Minuten (drei Index-Varianten werden gebaut).
-- Danach das SELECT unter dem Block ausführen und als
-- logs/ctx_f2b_pruef1.csv exportieren.
-- =====================================================================

DECLARE
  c_reihenfolge CONSTANT VARCHAR2(12) := 'PUNKT_ZUERST';   -- oder 'KOMMA_ZUERST'
  TYPE t_list IS TABLE OF VARCHAR2(10);
  TYPE t_nls  IS TABLE OF VARCHAR2(200) INDEX BY VARCHAR2(40);
  folge t_list;
  orig  t_nls;
  zn    NUMBER := 1000;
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
    RETURN TO_CHAR(ROUND((dbms_utility.get_time - t) / 100, 1)) || 's';
  END;
  FUNCTION zeichen(st VARCHAR2) RETURN VARCHAR2 IS
  BEGIN
    RETURN CASE st WHEN 'positiv' THEN '+' WHEN 'negativ' THEN '-' WHEN 'neutral' THEN 'o' ELSE '~' END;
  END;
  PROCEDURE still(stmt VARCHAR2) IS
  BEGIN
    EXECUTE IMMEDIATE stmt;
  EXCEPTION WHEN OTHERS THEN NULL;
  END;
  PROCEDURE info(p_was VARCHAR2, p_sql VARCHAR2) IS
    c SYS_REFCURSOR;
    v VARCHAR2(4000);
    n PLS_INTEGER := 0;
  BEGIN
    OPEN c FOR p_sql;
    LOOP
      FETCH c INTO v;
      EXIT WHEN c%NOTFOUND;
      n := n + 1;
      p(p_was || ': ' || v);
    END LOOP;
    CLOSE c;
    IF n = 0 THEN p(p_was || ': (keine Zeilen)'); END IF;
  EXCEPTION WHEN OTHERS THEN
    IF c%ISOPEN THEN CLOSE c; END IF;
    p(p_was || ': ' || fehler(SQLERRM));
  END;
  -- ------------------------------------------------------------ NLS
  FUNCTION nls_info RETURN VARCHAR2 IS
    x VARCHAR2(400);
  BEGIN
    SELECT LISTAGG(parameter || '=' || value, ' ') WITHIN GROUP (ORDER BY parameter) INTO x
      FROM nls_session_parameters
     WHERE parameter IN ('NLS_LANGUAGE', 'NLS_TERRITORY', 'NLS_NUMERIC_CHARACTERS');
    RETURN x;
  END;
  PROCEDURE nls_setzen(par VARCHAR2, val VARCHAR2, p_still BOOLEAN DEFAULT TRUE) IS
  BEGIN
    EXECUTE IMMEDIATE 'ALTER SESSION SET ' || par || ' = ''' || REPLACE(val, '''', '''''') || '''';
  EXCEPTION WHEN OTHERS THEN
    BEGIN
      -- manche Parameter (z. B. NLS_NCHAR_CONV_EXCP) wollen den Wert ohne Anführungszeichen
      EXECUTE IMMEDIATE 'ALTER SESSION SET ' || par || ' = ' || val;
    EXCEPTION WHEN OTHERS THEN
      IF NOT p_still THEN RAISE; END IF;
    END;
  END;
  PROCEDURE nls_zurueck IS
    par VARCHAR2(40);
  BEGIN
    -- Sprache und Gebiet zuerst: sie setzen die abhängigen Werte zurück
    nls_setzen('NLS_LANGUAGE', orig('NLS_LANGUAGE'));
    nls_setzen('NLS_TERRITORY', orig('NLS_TERRITORY'));
    par := orig.FIRST;
    WHILE par IS NOT NULL LOOP
      IF par NOT IN ('NLS_LANGUAGE', 'NLS_TERRITORY') THEN
        nls_setzen(par, orig(par));
      END IF;
      par := orig.NEXT(par);
    END LOOP;
  END;
  PROCEDURE stellen(s VARCHAR2) IS
  BEGIN
    nls_zurueck;
    IF s = 'AMERICAN' THEN
      nls_setzen('NLS_LANGUAGE', 'AMERICAN', FALSE);
      nls_setzen('NLS_TERRITORY', 'AMERICA', FALSE);
    ELSIF s = 'PUNKT' THEN
      nls_setzen('NLS_NUMERIC_CHARACTERS', '.,', FALSE);
    END IF;
  END;
  -- ------------------------------------------------------------ Sentiment
  FUNCTION senti(p_index VARCHAR2, p_key VARCHAR2, p_topic VARCHAR2, p_klass VARCHAR2) RETURN NUMBER IS
    v NUMBER;
  BEGIN
    EXECUTE IMMEDIATE 'BEGIN :v := ctx_doc.sentiment_aggregate(index_name => :i, textkey => :k, '
                   || 'topic => :t, clsfier_name => :c); END;'
      USING OUT v, IN p_index, IN p_key, IN p_topic, IN p_klass;
    RETURN v;
  END;
  PROCEDURE zeile(p_was VARCHAR2, p_index VARCHAR2, p_tab VARCHAR2 DEFAULT 'CTXS_PRUEF_SA',
                  p_topic VARCHAR2 DEFAULT NULL, p_klass VARCHAR2 DEFAULT NULL,
                  p_schl VARCHAR2 DEFAULT 'ROWID', p_rolle VARCHAR2 DEFAULT 'TEST',
                  p_wo VARCHAR2 DEFAULT NULL) IS
    c     SYS_REFCURSOR;
    v_id  NUMBER;
    v_rid VARCHAR2(30);
    v_st  VARCHAR2(8);
    v     NUMBER;
    s     VARCHAR2(3000);
    f     VARCHAR2(600);
    n_ok  PLS_INTEGER := 0;
    n_err PLS_INTEGER := 0;
    n_nz  PLS_INTEGER := 0;
    n_pn  PLS_INTEGER := 0;
    n_hit PLS_INTEGER := 0;
    n_p   PLS_INTEGER := 0;
    n_n   PLS_INTEGER := 0;
    s_p   NUMBER := 0;
    s_n   NUMBER := 0;
    t     NUMBER := dbms_utility.get_time;
  BEGIN
    ctx_doc.set_key_type(p_schl);
    OPEN c FOR 'SELECT id, ROWIDTOCHAR(ROWID), stimmung FROM ' || p_tab
            || ' WHERE rolle = ''' || p_rolle || '''' || p_wo || ' ORDER BY id';
    LOOP
      FETCH c INTO v_id, v_rid, v_st;
      EXIT WHEN c%NOTFOUND;
      BEGIN
        v := senti(p_index, CASE WHEN p_schl = 'ROWID' THEN v_rid ELSE TO_CHAR(v_id) END, p_topic, p_klass);
        n_ok := n_ok + 1;
        IF NVL(v, 0) <> 0 THEN n_nz := n_nz + 1; END IF;
        IF v_st = 'positiv' THEN
          n_p := n_p + 1;
          n_pn := n_pn + 1;
          s_p := s_p + NVL(v, 0);
          IF v > 0 THEN n_hit := n_hit + 1; END IF;
        ELSIF v_st = 'negativ' THEN
          n_n := n_n + 1;
          n_pn := n_pn + 1;
          s_n := s_n + NVL(v, 0);
          IF v < 0 THEN n_hit := n_hit + 1; END IF;
        END IF;
        s := s || ' ' || zeichen(v_st) || v_id || '=' || NVL(TO_CHAR(ROUND(v, 1)), 'null');
      EXCEPTION WHEN OTHERS THEN
        n_err := n_err + 1;
        IF f IS NULL THEN f := fehler(SQLERRM); END IF;
        s := s || ' ' || zeichen(v_st) || v_id || '=ERR';
      END;
    END LOOP;
    CLOSE c;
    p(RPAD(p_was, GREATEST(44, LENGTH(p_was))) || ' | ok ' || n_ok || ' <>0 ' || n_nz
      || ' richtig ' || n_hit || '/' || n_pn
      || ' | avg+ ' || CASE WHEN n_p > 0 THEN TO_CHAR(ROUND(s_p / n_p, 1)) ELSE '-' END
      || ' avg- ' || CASE WHEN n_n > 0 THEN TO_CHAR(ROUND(s_n / n_n, 1)) ELSE '-' END
      || ' | ' || sek(t) || ' |' || s);
    IF f IS NOT NULL THEN
      p(RPAD(' ', 44) || ' | Fehler (' || n_err || 'x): ' || f);
    END IF;
  EXCEPTION WHEN OTHERS THEN
    IF c%ISOPEN THEN CLOSE c; END IF;
    p(p_was || ': ' || fehler(SQLERRM));
  END;
  PROCEDURE segmente(p_was VARCHAR2) IS
    c  SYS_REFCURSOR;
    sc NUMBER;
    sn VARCHAR2(1200);
    n  PLS_INTEGER;
  BEGIN
    ctx_doc.set_key_type('ROWID');
    FOR d IN (SELECT id, ROWIDTOCHAR(ROWID) rid FROM ctxs_pruef_sa WHERE id IN (101, 105, 111, 112) ORDER BY id) LOOP
      BEGIN
        EXECUTE IMMEDIATE 'DELETE FROM ctxs_pruef_sa_seg';
        EXECUTE IMMEDIATE 'BEGIN ctx_doc.sentiment(:1, :2, :3, :4); END;'
          USING 'CTXS_PRUEF_SA_IX', d.rid, 'ferry', 'CTXS_PRUEF_SA_SEG';
        n := 0;
        OPEN c FOR q'~SELECT score, REPLACE(DBMS_LOB.SUBSTR(snippet, 300, 1), CHR(10), ' ') FROM ctxs_pruef_sa_seg~';
        LOOP
          FETCH c INTO sc, sn;
          EXIT WHEN c%NOTFOUND;
          n := n + 1;
          p('   ' || p_was || ' SENTIMENT ' || d.id || ' ferry: ' || NVL(TO_CHAR(sc), 'null') || ' | ' || sn);
        END LOOP;
        CLOSE c;
        IF n = 0 THEN
          p('   ' || p_was || ' SENTIMENT ' || d.id || ' ferry: keine Abschnitte');
        END IF;
      EXCEPTION WHEN OTHERS THEN
        IF c%ISOPEN THEN CLOSE c; END IF;
        p('   ' || p_was || ' SENTIMENT ' || d.id || ': ' || fehler(SQLERRM));
      END;
    END LOOP;
  END;
  PROCEDURE variante(p_kurz VARCHAR2, p_was VARCHAR2, p_bau VARCHAR2, p_attr VARCHAR2, p_param VARCHAR2) IS
    ok BOOLEAN := TRUE;
    t  NUMBER;
  BEGIN
    still('DROP INDEX ctxs_pruef_sa_v_ix FORCE');
    still(q'~BEGIN ctx_ddl.drop_preference('CTXS_PRUEF_SA_VLEX'); END;~');
    stellen(p_bau);
    t := dbms_utility.get_time;
    BEGIN
      ctx_ddl.create_preference('CTXS_PRUEF_SA_VLEX', 'AUTO_LEXER');
      IF p_attr IS NOT NULL THEN
        ctx_ddl.set_attribute('CTXS_PRUEF_SA_VLEX', 'LANGUAGE', p_attr);
      END IF;
      EXECUTE IMMEDIATE 'CREATE INDEX ctxs_pruef_sa_v_ix ON ctxs_pruef_sa_v (text) INDEXTYPE IS ctxsys.context '
                     || 'PARAMETERS (''LEXER ctxs_pruef_sa_vlex' || p_param || ''')';
      p('--- ' || p_kurz || ' ' || p_was || ': Index gebaut in Einstellung ' || p_bau || ' (' || sek(t) || ')');
    EXCEPTION WHEN OTHERS THEN
      ok := FALSE;
      p('!!  ' || p_kurz || ' ' || p_was || ': ' || fehler(SQLERRM));
    END;
    still(q'~BEGIN ctx_ddl.drop_preference('CTXS_PRUEF_SA_VLEX'); END;~');
    IF ok THEN
      FOR i IN 1 .. folge.COUNT LOOP
        stellen(folge(i));
        zeile(p_kurz || ' ' || folge(i) || ' gesamt', 'CTXS_PRUEF_SA_V_IX', 'CTXS_PRUEF_SA_V');
      END LOOP;
    END IF;
    nls_zurueck;
    still('DROP INDEX ctxs_pruef_sa_v_ix FORCE');
  END;
  PROCEDURE sprachen IS
    s VARCHAR2(3000);
    x VARCHAR2(100);
  BEGIN
    still(q'~BEGIN ctx_ddl.drop_policy('CTXS_PRUEF_SA_APOL'); END;~');
    still(q'~BEGIN ctx_ddl.drop_preference('CTXS_PRUEF_SA_ALEX'); END;~');
    ctx_ddl.create_preference('CTXS_PRUEF_SA_ALEX', 'AUTO_LEXER');
    ctx_ddl.create_policy('CTXS_PRUEF_SA_APOL', lexer => 'CTXS_PRUEF_SA_ALEX');
    FOR d IN (SELECT id, stimmung, text FROM ctxs_pruef_sa WHERE rolle = 'TEST' ORDER BY id) LOOP
      BEGIN
        x := NULL;
        EXECUTE IMMEDIATE 'DECLARE l ctx_doc.language_tab; BEGIN ctx_doc.policy_languages(:p, :d, l); '
                       || 'IF l.COUNT > 0 THEN :x := l(l.FIRST).language || ''='' || ROUND(l(l.FIRST).score, 2); '
                       || 'END IF; END;'
          USING IN 'CTXS_PRUEF_SA_APOL', IN d.text, OUT x;
        s := s || ' ' || zeichen(d.stimmung) || d.id || '=' || NVL(x, '?');
      EXCEPTION WHEN OTHERS THEN
        s := s || ' ' || d.id || '=ERR ' || SUBSTR(fehler(SQLERRM), 1, 80);
      END;
    END LOOP;
    p('A6 Spracherkennung (POLICY_LANGUAGES):' || s);
    still(q'~BEGIN ctx_ddl.drop_policy('CTXS_PRUEF_SA_APOL'); END;~');
    still(q'~BEGIN ctx_ddl.drop_preference('CTXS_PRUEF_SA_ALEX'); END;~');
  EXCEPTION WHEN OTHERS THEN
    p('!!  A6: ' || fehler(SQLERRM));
    still(q'~BEGIN ctx_ddl.drop_policy('CTXS_PRUEF_SA_APOL'); END;~');
    still(q'~BEGIN ctx_ddl.drop_preference('CTXS_PRUEF_SA_ALEX'); END;~');
  END;
  PROCEDURE wissensbasis IS
    nt NUMBER;
  BEGIN
    still(q'~BEGIN ctx_ddl.drop_policy('CTXS_PRUEF_SA_POL'); END;~');
    ctx_ddl.create_policy('CTXS_PRUEF_SA_POL');
    BEGIN
      EXECUTE IMMEDIATE 'DECLARE th ctx_doc.theme_tab; BEGIN ctx_doc.policy_themes(:p, :d, th); :n := th.COUNT; END;'
        USING IN 'CTXS_PRUEF_SA_POL',
              IN 'The ferry was late and the crew was rude, but the harbour restaurant served excellent fish.',
              OUT nt;
      p('A7 Wissensbasis (POLICY_THEMES): ' || nt || ' Themen gefunden');
    EXCEPTION WHEN OTHERS THEN
      p('A7 Wissensbasis (POLICY_THEMES): ' || fehler(SQLERRM));
    END;
    still(q'~BEGIN ctx_ddl.drop_policy('CTXS_PRUEF_SA_POL'); END;~');
  EXCEPTION WHEN OTHERS THEN
    p('!!  A7: ' || fehler(SQLERRM));
    still(q'~BEGIN ctx_ddl.drop_policy('CTXS_PRUEF_SA_POL'); END;~');
  END;
BEGIN
  DELETE FROM ctxs_pruef_out WHERE n BETWEEN 1000 AND 1999;
  FOR r IN (SELECT parameter, value FROM nls_session_parameters) LOOP
    orig(r.parameter) := r.value;
  END LOOP;
  IF c_reihenfolge = 'KOMMA_ZUERST' THEN
    folge := t_list('ORIGINAL', 'PUNKT', 'AMERICAN');
  ELSE
    folge := t_list('AMERICAN', 'PUNKT', 'ORIGINAL');
  END IF;
  still('DROP TABLE ctxs_pruef_sa_seg PURGE');
  still('DROP TABLE ctxs_pruef_sa_v PURGE');
  EXECUTE IMMEDIATE 'CREATE TABLE ctxs_pruef_sa_seg (snippet CLOB, score NUMBER)';
  EXECUTE IMMEDIATE 'CREATE TABLE ctxs_pruef_sa_v AS SELECT * FROM ctxs_pruef_sa';
  p('F2b Pruefung 2 - Standard-Klassifizierer, ' || c_reihenfolge || ', ' || TO_CHAR(SYSDATE, 'YYYY-MM-DD HH24:MI:SS'));
  p('Sitzung: ' || nls_info);
  -- A0 Umgebung (noch kein Lexer- oder Sentiment-Aufruf) -------------------
  info('A0 Version', q'~SELECT banner_full FROM v$version WHERE ROWNUM = 1~');
  info('A0 DB-NLS', q'~SELECT LISTAGG(parameter || '=' || value, ' ') WITHIN GROUP (ORDER BY parameter)
                         FROM nls_database_parameters
                        WHERE parameter IN ('NLS_CHARACTERSET', 'NLS_LANGUAGE', 'NLS_TERRITORY')~');
  info('A0 Index', q'~SELECT idx_name || ' ' || idx_type || ' ' || idx_status || ' docs=' || idx_docid_count
                        FROM ctx_user_indexes WHERE idx_name LIKE 'CTXS\_PRUEF\_SA%' ESCAPE '\' ORDER BY 1~');
  info('A0 Objekte', q'~SELECT ixo_index_name || ' ' || ixo_class || '=' || ixo_object FROM ctx_user_index_objects
                          WHERE ixo_index_name LIKE 'CTXS\_PRUEF\_SA%' ESCAPE '\'
                            AND ixo_class IN ('LEXER', 'STOPLIST', 'WORDLIST') ORDER BY 1~');
  info('A0 Werte', q'~SELECT ixv_index_name || ' ' || ixv_class || '.' || ixv_attribute || '=' || ixv_value
                        FROM ctx_user_index_values WHERE ixv_index_name LIKE 'CTXS\_PRUEF\_SA%' ESCAPE '\' ORDER BY 1~');
  info('A0 Indexfehler', q'~SELECT err_index_name || ': ' || err_text FROM ctx_user_index_errors
                              WHERE err_index_name LIKE 'CTXS\_PRUEF\_SA%' ESCAPE '\'~');
  info('A0 Klassifizierer', q'~SELECT pre_owner || '.' || pre_name || ' ' || pre_object FROM ctx_preferences
                                 WHERE pre_class = 'CLASSIFIER' ORDER BY 1~');
  info('A0 Klassifizierer-Werte', q'~SELECT prv_owner || '.' || prv_preference || ' ' || prv_attribute || '=' || prv_value
                                       FROM ctx_preference_values
                                      WHERE (prv_owner, prv_preference) IN
                                            (SELECT pre_owner, pre_name FROM ctx_preferences
                                              WHERE pre_object = 'SENTIMENT_CLASSIFIER') ORDER BY 1~');
  info('A0 CTXSYS-Objekte', q'~SELECT object_type || ' ' || object_name FROM all_objects
                                 WHERE owner = 'CTXSYS'
                                   AND (object_name LIKE '%SENT%' OR object_name LIKE '%\_SA\_%' ESCAPE '\')
                                 ORDER BY 1~');
  info('A0 fremde Mining-Modelle', q'~SELECT owner || '.' || model_name || ' ' || mining_function || '/' || algorithm
                                        FROM all_mining_models WHERE owner <> USER ORDER BY 1~');
  -- A1 Haupt-Index in allen Einstellungen (erster Sentiment-Aufruf hier) ---
  FOR i IN 1 .. folge.COUNT LOOP
    stellen(folge(i));
    p('--- A1 CTXS_PRUEF_SA_IX (AUTO_LEXER aus Pruefung 1), ' || nls_info);
    zeile('A1 ' || folge(i) || ' gesamt', 'CTXS_PRUEF_SA_IX');
    zeile('A1 ' || folge(i) || ' Thema ferry', 'CTXS_PRUEF_SA_IX', p_topic => 'ferry');
    IF i = 1 THEN
      zeile('A1 ' || folge(i) || ' gesamt, PRIMARY_KEY', 'CTXS_PRUEF_SA_IX', p_schl => 'PRIMARY_KEY');
      zeile('A1 ' || folge(i) || ' Trainingsdokumente', 'CTXS_PRUEF_SA_IX', p_rolle => 'TRAIN');
      segmente('A1 ' || folge(i));
    END IF;
  END LOOP;
  nls_zurueck;
  -- A2..A4 Index-Varianten auf einer Kopie der Tabelle ---------------------
  variante('A2', 'AUTO_LEXER Standard', 'AMERICAN', NULL, NULL);
  variante('A3', 'AUTO_LEXER LANGUAGE=ENGLISH', 'ORIGINAL', 'ENGLISH', NULL);
  variante('A4', 'AUTO_LEXER mit Sprachspalte', 'ORIGINAL', NULL, ' LANGUAGE COLUMN sprache');
  -- A5 Kontrolle BASIC_LEXER -----------------------------------------------
  stellen(folge(1));
  zeile('A5 BASIC_LEXER (Kontrolle) ' || folge(1), 'CTXS_PRUEF_SA_B_IX');
  nls_zurueck;
  -- A6, A7 -----------------------------------------------------------------
  sprachen;
  wissensbasis;
  -- Ende -------------------------------------------------------------------
  ctx_doc.set_key_type('ROWID');
  still('DROP TABLE ctxs_pruef_sa_seg PURGE');
  still('DROP TABLE ctxs_pruef_sa_v PURGE');
  nls_zurueck;
  p('fertig, Sitzung zurueckgesetzt: ' || nls_info);
  COMMIT;
  dbms_output.put_line('Pruefung 2 fertig: ' || (zn - 1000) || ' Zeilen in CTXS_PRUEF_OUT (N ab 1001).');
EXCEPTION WHEN OTHERS THEN
  p('ABBRUCH: ' || fehler(SQLERRM) || ' ' || fehler(dbms_utility.format_error_backtrace));
  BEGIN nls_zurueck; EXCEPTION WHEN OTHERS THEN NULL; END;
  COMMIT;
  RAISE;
END;
/

SELECT n, txt FROM ctxs_pruef_out WHERE n BETWEEN 1000 AND 1999 ORDER BY n;
