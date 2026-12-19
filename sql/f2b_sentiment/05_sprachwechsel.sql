-- =====================================================================
-- CTX Studio Deluxe - Stufe F2b (Sentiment), Prüfung 5
-- Wirkt ein Sprachwechsel (NLS_LANGUAGE) vor jedem Aufruf verlässlich?
-- ---------------------------------------------------------------------
-- Vorher: 01 (Index CTXS_PRUEF_SA_IX steht noch). FRISCHE SITZUNG nötig,
-- denn L1 prüft, ob der erste Aufruf einer Sitzung anders bewertet.
-- In SQL*Plus: 00b_sprachwechsel_sqlplus.sql (meldet sich selbst neu an).
--
-- Bewertet werden 24 Aufrufe mit abwechselnd englischen und deutschen
-- Testdokumenten (101, 201, 102, 202 ...). Soll = Wert aus Prüfung 2 in der
-- richtigen Sprache (englisch unter AMERICAN, deutsch unter GERMAN).
--   L1  ohne Wechsel, Sitzungssprache, erster Lauf der Sitzung
--   L2  ohne Wechsel, zweiter Lauf
--   L3  Wechsel nur NLS_LANGUAGE AMERICAN/GERMAN, nach jedem Aufruf zurück
--   L4  wie L3, wiederholt (stabil?)
--   L5  Wechsel mit ENGLISH statt AMERICAN
--   L6  Wechsel von Sprache und Gebiet (AMERICAN/AMERICA, GERMAN/GERMANY)
--   L7  wie L3, vorher je ein CTX_DOC.SENTIMENT in der anderen Sprache
--       (in Prüfung 2 griff der Wechsel danach erst einen Aufruf später)
--   L8  wie L3 mit Schlüsseltyp PRIMARY_KEY statt ROWID
--   L9  wie L3 mit Thema: "ferry" bzw. "Fähre" (Soll nur englisch bekannt)
--   L10 ohne Wechsel nach allen Wechseln
-- Je Zeile: richtig x/y (en, de), Dauer, dann je Aufruf id=Wert, "!" = weicht
-- vom Soll ab, "?" = kein Soll bekannt.
-- Die Sitzung wird am Ende auf ihre NLS-Werte zurückgesetzt.
-- Ergebnis: SELECT unter dem Block (CSV) bzw. logs\ctx_f2b_pruef3.txt
-- =====================================================================

DECLARE
  TYPE t_nls  IS TABLE OF VARCHAR2(200) INDEX BY VARCHAR2(40);
  TYPE t_num  IS TABLE OF NUMBER INDEX BY PLS_INTEGER;
  TYPE t_txt  IS TABLE OF VARCHAR2(30) INDEX BY PLS_INTEGER;
  TYPE t_ids  IS TABLE OF NUMBER;
  orig   t_nls;
  soll   t_num;                      -- Gesamtwert in der richtigen Sprache
  soll_t t_num;                      -- Thema ferry (nur englisch bekannt)
  rid    t_txt;                      -- ROWID je Dokument
  folge  t_ids := t_ids(101, 201, 102, 202, 103, 203, 104, 204, 105, 201, 106, 202,
                        107, 203, 108, 204, 109, 201, 110, 202, 111, 203, 112, 204);
  zn     NUMBER := 3000;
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
      EXECUTE IMMEDIATE 'ALTER SESSION SET ' || par || ' = ' || val;
    EXCEPTION WHEN OTHERS THEN
      IF NOT p_still THEN RAISE; END IF;
    END;
  END;
  PROCEDURE nls_zurueck IS
    par VARCHAR2(40);
  BEGIN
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
  -- so würde es das Studio machen: Sprache (ggf. Gebiet) setzen, danach zurück
  PROCEDURE sprache_setzen(p_sprache VARCHAR2, p_gebiet VARCHAR2) IS
  BEGIN
    nls_setzen('NLS_LANGUAGE', p_sprache, FALSE);
    IF p_gebiet IS NOT NULL THEN
      nls_setzen('NLS_TERRITORY', p_gebiet, FALSE);
    END IF;
  END;
  PROCEDURE sprache_zurueck(p_gebiet BOOLEAN) IS
  BEGIN
    nls_setzen('NLS_LANGUAGE', orig('NLS_LANGUAGE'), FALSE);
    IF p_gebiet THEN
      nls_setzen('NLS_TERRITORY', orig('NLS_TERRITORY'), FALSE);
      nls_setzen('NLS_NUMERIC_CHARACTERS', orig('NLS_NUMERIC_CHARACTERS'), FALSE);
    END IF;
  END;
  -- ------------------------------------------------------------ Sentiment
  FUNCTION senti(p_key VARCHAR2, p_topic VARCHAR2) RETURN NUMBER IS
    v NUMBER;
  BEGIN
    EXECUTE IMMEDIATE 'BEGIN :v := ctx_doc.sentiment_aggregate(index_name => :i, textkey => :k, topic => :t); END;'
      USING OUT v, IN 'CTXS_PRUEF_SA_IX', IN p_key, IN p_topic;
    RETURN v;
  END;
  PROCEDURE abschnitt IS
  BEGIN
    ctx_doc.set_key_type('ROWID');
    EXECUTE IMMEDIATE 'DELETE FROM ctxs_pruef_sa_seg5';
    EXECUTE IMMEDIATE 'BEGIN ctx_doc.sentiment(:1, :2, :3, :4); END;'
      USING 'CTXS_PRUEF_SA_IX', rid(105), 'ferry', 'CTXS_PRUEF_SA_SEG5';
  END;
  -- p_wechsel: NULL = Sitzungssprache, sonst NLS_LANGUAGE für englische Dokumente
  -- p_gebiet:  auch NLS_TERRITORY wechseln
  -- p_zwischen: NULL | 'ABSCHNITT' (vorher CTX_DOC.SENTIMENT in der anderen Sprache)
  -- p_schl: 'ROWID' | 'PRIMARY_KEY'; p_thema: mit Thema ferry/Fähre
  PROCEDURE lauf(p_was VARCHAR2, p_wechsel VARCHAR2 DEFAULT NULL, p_gebiet BOOLEAN DEFAULT FALSE,
                 p_zwischen VARCHAR2 DEFAULT NULL, p_schl VARCHAR2 DEFAULT 'ROWID',
                 p_thema BOOLEAN DEFAULT FALSE) IS
    id    NUMBER;
    v     NUMBER;
    s_ist NUMBER;
    s     VARCHAR2(3000);
    f     VARCHAR2(600);
    ok_en PLS_INTEGER := 0;
    n_en  PLS_INTEGER := 0;
    ok_de PLS_INTEGER := 0;
    n_de  PLS_INTEGER := 0;
    t     NUMBER := dbms_utility.get_time;
    t1    VARCHAR2(20);
  BEGIN
    ctx_doc.set_key_type(p_schl);
    FOR i IN 1 .. folge.COUNT LOOP
      id := folge(i);
      BEGIN
        IF p_zwischen = 'ABSCHNITT' THEN
          -- Abschnitt in der jeweils anderen Sprache, dann Wechsel
          sprache_setzen(CASE WHEN deutsch(id) THEN p_wechsel ELSE 'GERMAN' END,
                         CASE WHEN p_gebiet THEN CASE WHEN deutsch(id) THEN 'AMERICA' ELSE 'GERMANY' END END);
          abschnitt;
          ctx_doc.set_key_type(p_schl);
        END IF;
        IF p_wechsel IS NOT NULL THEN
          sprache_setzen(CASE WHEN deutsch(id) THEN 'GERMAN' ELSE p_wechsel END,
                         CASE WHEN p_gebiet THEN CASE WHEN deutsch(id) THEN 'GERMANY' ELSE 'AMERICA' END END);
        END IF;
        v := senti(CASE WHEN p_schl = 'ROWID' THEN rid(id) ELSE TO_CHAR(id) END,
                   CASE WHEN NOT p_thema THEN NULL WHEN deutsch(id) THEN UNISTR('F\00E4hre') ELSE 'ferry' END);
        IF p_wechsel IS NOT NULL THEN
          sprache_zurueck(p_gebiet);
        END IF;
        IF i = 1 THEN t1 := sek(t); END IF;
        IF p_thema THEN
          s_ist := CASE WHEN soll_t.EXISTS(id) THEN soll_t(id) END;
        ELSE
          s_ist := soll(id);
        END IF;
        IF s_ist IS NULL THEN
          s := s || ' ' || id || '=' || NVL(TO_CHAR(v), 'null') || '?';
        ELSE
          IF deutsch(id) THEN n_de := n_de + 1; ELSE n_en := n_en + 1; END IF;
          IF v = s_ist THEN
            IF deutsch(id) THEN ok_de := ok_de + 1; ELSE ok_en := ok_en + 1; END IF;
            s := s || ' ' || id || '=' || TO_CHAR(v);
          ELSE
            s := s || ' ' || id || '=' || NVL(TO_CHAR(v), 'null') || '!';
          END IF;
        END IF;
      EXCEPTION WHEN OTHERS THEN
        IF f IS NULL THEN f := fehler(SQLERRM); END IF;
        s := s || ' ' || id || '=ERR';
        BEGIN sprache_zurueck(p_gebiet); EXCEPTION WHEN OTHERS THEN NULL; END;
      END;
    END LOOP;
    nls_zurueck;
    p(RPAD(p_was, 44) || ' | richtig ' || (ok_en + ok_de) || '/' || (n_en + n_de)
      || ' (en ' || ok_en || '/' || n_en || ', de ' || ok_de || '/' || n_de || ')'
      || ' | ' || sek(t) || ', 1. Aufruf ' || t1 || ' |' || s);
    IF f IS NOT NULL THEN
      p(RPAD(' ', 44) || ' | Fehler: ' || f);
    END IF;
  EXCEPTION WHEN OTHERS THEN
    BEGIN nls_zurueck; EXCEPTION WHEN OTHERS THEN NULL; END;
    p(p_was || ': ' || fehler(SQLERRM));
  END;
BEGIN
  DELETE FROM ctxs_pruef_out WHERE n BETWEEN 3000 AND 3999;
  FOR r IN (SELECT parameter, value FROM nls_session_parameters) LOOP
    orig(r.parameter) := r.value;
  END LOOP;
  FOR r IN (SELECT id, ROWIDTOCHAR(ROWID) rr FROM ctxs_pruef_sa WHERE rolle = 'TEST') LOOP
    rid(r.id) := r.rr;
  END LOOP;
  -- Soll aus Prüfung 2 (englisch unter AMERICAN, deutsch unter GERMAN)
  soll(101) := 26;  soll(102) := 62;  soll(103) := 51;  soll(104) := 58;
  soll(105) := -41; soll(106) := -70; soll(107) := -75; soll(108) := -5;
  soll(109) := 25;  soll(110) := 26;  soll(111) := 28;  soll(112) := -44;
  soll(201) := 81;  soll(202) := -82; soll(203) := 63;  soll(204) := -100;
  soll_t(101) := 41; soll_t(102) := 0; soll_t(103) := 0;  soll_t(104) := 0;
  soll_t(105) := -43; soll_t(106) := 0; soll_t(107) := 0; soll_t(108) := 0;
  soll_t(109) := 25; soll_t(110) := 26; soll_t(111) := 31; soll_t(112) := -39;
  still('DROP TABLE ctxs_pruef_sa_seg5 PURGE');
  EXECUTE IMMEDIATE 'CREATE TABLE ctxs_pruef_sa_seg5 (snippet CLOB, score NUMBER)';
  p('F2b Pruefung 5 - Sprachwechsel je Aufruf, ' || TO_CHAR(SYSDATE, 'YYYY-MM-DD HH24:MI:SS'));
  p('Sitzung: ' || nls_info || ', SID ' || SYS_CONTEXT('USERENV', 'SID'));
  -- noch kein Lexer- oder Sentiment-Aufruf bis hierher
  lauf('L1 ohne Wechsel, erster Lauf');
  lauf('L2 ohne Wechsel, zweiter Lauf');
  lauf('L3 Wechsel AMERICAN/GERMAN', 'AMERICAN');
  lauf('L4 Wechsel AMERICAN/GERMAN, wiederholt', 'AMERICAN');
  lauf('L5 Wechsel ENGLISH/GERMAN', 'ENGLISH');
  lauf('L6 Wechsel mit Gebiet', 'AMERICAN', p_gebiet => TRUE);
  lauf('L7 Wechsel, vorher SENTIMENT andere Sprache', 'AMERICAN', p_zwischen => 'ABSCHNITT');
  lauf('L8 Wechsel, PRIMARY_KEY', 'AMERICAN', p_schl => 'PRIMARY_KEY');
  lauf('L9 Wechsel, Thema ferry/Faehre', 'AMERICAN', p_thema => TRUE);
  lauf('L10 ohne Wechsel, nach allen Wechseln');
  ctx_doc.set_key_type('ROWID');
  still('DROP TABLE ctxs_pruef_sa_seg5 PURGE');
  nls_zurueck;
  p('fertig, Sitzung zurueckgesetzt: ' || nls_info);
  COMMIT;
  dbms_output.put_line('Pruefung 5 fertig: ' || (zn - 3000) || ' Zeilen in CTXS_PRUEF_OUT (N ab 3001).');
EXCEPTION WHEN OTHERS THEN
  p('ABBRUCH: ' || fehler(SQLERRM) || ' ' || fehler(dbms_utility.format_error_backtrace));
  BEGIN nls_zurueck; EXCEPTION WHEN OTHERS THEN NULL; END;
  still('DROP TABLE ctxs_pruef_sa_seg5 PURGE');
  COMMIT;
  RAISE;
END;
/

SELECT n, txt FROM ctxs_pruef_out WHERE n BETWEEN 3000 AND 3999 ORDER BY n;
