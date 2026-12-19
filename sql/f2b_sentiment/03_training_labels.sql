-- =====================================================================
-- CTX Studio Deluxe - Stufe F2b (Sentiment), Prüfung 3 von 4
-- Welche Labels erwartet CTX_CLS.SA_TRAIN_MODEL?
-- ---------------------------------------------------------------------
-- Vorher: 01 (und am besten 02), danach NEU VERBINDEN.
-- Trainiert wird auf CTXS_PRUEF_SA_B_IX (BASIC_LEXER), bewertet werden die
-- englischen Testdokumente 101-112, die nicht im Training sind.
-- CTX_CLS läuft hier mit NLS_NUMERIC_CHARACTERS = '.,' (wegen KMEAN);
-- B1 und B11 prüfen, was das Komma bei Bewertung und Training macht.
--
--   B1   Doku-Schema aus Tabelle CTXS_PRUEF_SA_KAT: 1 positiv, 2 negativ,
--        0 neutral -> Klassifizierer CTXS_PRUEF_SA_DOKU (BLEIBT für Versuche
--        im Studio); bewertet auf Test- und Trainingsdokumenten, auf dem
--        AUTO_LEXER-Index und mit dem Komma der Sitzung
--   B2   nur 1/2 ohne neutral (View)       B3  vertauscht 2/1
--   B4   1 positiv, 0 negativ              B5  1 positiv, -1 negativ
--   B6   1/2 und neutral als 3             B7  Text 'positive'/'negative'
--   B8   nur eine Klasse
--   B9   Training auf dem AUTO_LEXER-Index
--   B10  mit eigener SENTIMENT_CLASSIFIER-Preference; Bewertung mit dem
--        Namen der Preference statt des Klassifizierers; Bewertung nach
--        Entfernen der Preference
--   B11  Training mit Komma als Dezimalzeichen
--   B12  Name schon vergeben (DOKU noch einmal)
--   B13  Name mit 25 Byte (Oracle-Doku: höchstens 24)
-- Nach jedem Training und Entfernen steht, welche Objekte neu sind bzw.
-- weg sind ("neu:", "weg:"); sie landen auch in CTXS_PRUEF_SA_OBJ.
-- Zeilen wie in Prüfung 2: richtig = positiv > 0 bzw. negativ < 0.
--
-- Dauer: einige Minuten (12 Trainings).
-- Danach das SELECT unter dem Block ausführen und als
-- logs/ctx_f2b_pruef2.csv exportieren.
-- =====================================================================

DECLARE
  c_arbeit CONSTANT VARCHAR2(2)  := '.,';
  c_b      CONSTANT VARCHAR2(30) := 'CTXS_PRUEF_SA_B_IX';
  c_a      CONSTANT VARCHAR2(30) := 'CTXS_PRUEF_SA_IX';
  c_kat    CONSTANT VARCHAR2(30) := 'CTXS_PRUEF_SA_KAT';
  c_en     CONSTANT VARCHAR2(40) := q'~ AND sprache = 'english'~';
  TYPE t_set IS TABLE OF VARCHAR2(1) INDEX BY VARCHAR2(300);
  bekannt  t_set;
  orig_num VARCHAR2(10);
  zn       NUMBER := 2000;
  ok       BOOLEAN;
  CURSOR c_obj IS
    SELECT object_type || ' ' || object_name AS kk, object_type AS typ, object_name AS onam
      FROM user_objects WHERE object_name NOT LIKE 'BIN$%'
    UNION ALL
    SELECT 'CTX-PREFERENCE ' || pre_name, 'CTX-PREFERENCE', pre_name FROM ctx_user_preferences
    UNION ALL
    SELECT 'CTX-INDEX ' || idx_name, 'CTX-INDEX', idx_name FROM ctx_user_indexes;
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
  PROCEDURE numerisch(x VARCHAR2) IS
  BEGIN
    EXECUTE IMMEDIATE 'ALTER SESSION SET NLS_NUMERIC_CHARACTERS = ''' || x || '''';
  END;
  -- ------------------------------------------------------------ Objekte
  PROCEDURE schnappschuss(p_schritt VARCHAR2, p_melden BOOLEAN) IS
    x VARCHAR2(4000);
    d VARCHAR2(400);
  BEGIN
    FOR o IN c_obj LOOP
      IF NOT bekannt.EXISTS(o.kk) THEN
        bekannt(o.kk) := CASE WHEN p_melden THEN 'N' ELSE 'A' END;
        IF p_melden THEN
          d := o.kk;
          IF o.typ = 'MINING MODEL' THEN
            BEGIN
              SELECT o.kk || ' [' || mining_function || '/' || algorithm || ']' INTO d
                FROM user_mining_models WHERE model_name = o.onam;
            EXCEPTION WHEN OTHERS THEN NULL;
            END;
          END IF;
          x := SUBSTR(x || ', ' || d, 1, 3800);
          INSERT INTO ctxs_pruef_sa_obj (objekt_typ, objekt_name, schritt)
          VALUES (o.typ, o.onam, SUBSTR(p_schritt, 1, 60));
        END IF;
      END IF;
    END LOOP;
    IF x IS NOT NULL THEN p('    neu: ' || SUBSTR(x, 3)); END IF;
  END;
  PROCEDURE verschwunden IS
    aktuell t_set;
    kk      VARCHAR2(300);
    nx      VARCHAR2(300);
    x       VARCHAR2(4000);
  BEGIN
    FOR o IN c_obj LOOP
      aktuell(o.kk) := 'J';
    END LOOP;
    kk := bekannt.FIRST;
    WHILE kk IS NOT NULL LOOP
      nx := bekannt.NEXT(kk);
      IF NOT aktuell.EXISTS(kk) THEN
        x := SUBSTR(x || ', ' || kk, 1, 3800);
        bekannt.DELETE(kk);
      END IF;
      kk := nx;
    END LOOP;
    IF x IS NOT NULL THEN p('    weg: ' || SUBSTR(x, 3)); END IF;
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
  -- ------------------------------------------------------------ Training
  FUNCTION trainiere(p_was VARCHAR2, p_name VARCHAR2, p_index VARCHAR2, p_cattab VARCHAR2,
                     p_catid VARCHAR2, p_pref VARCHAR2 DEFAULT NULL,
                     p_num VARCHAR2 DEFAULT c_arbeit) RETURN BOOLEAN IS
    t      NUMBER := dbms_utility.get_time;
    erfolg BOOLEAN := TRUE;
  BEGIN
    numerisch(p_num);
    BEGIN
      IF p_pref IS NULL THEN
        EXECUTE IMMEDIATE 'BEGIN ctx_cls.sa_train_model(clsfier_name => :1, index_name => :2, docid => :3, '
                       || 'cattab => :4, catdocid => :5, catid => :6); END;'
          USING p_name, p_index, 'ID', p_cattab, 'DOC_ID', p_catid;
      ELSE
        EXECUTE IMMEDIATE 'BEGIN ctx_cls.sa_train_model(clsfier_name => :1, index_name => :2, docid => :3, '
                       || 'cattab => :4, catdocid => :5, catid => :6, pref_name => :7); END;'
          USING p_name, p_index, 'ID', p_cattab, 'DOC_ID', p_catid, p_pref;
      END IF;
      p('ok  ' || p_was || ' -> ' || p_name || ' (' || sek(t) || ', NLS ' || p_num || ')');
    EXCEPTION WHEN OTHERS THEN
      erfolg := FALSE;
      p('!!  ' || p_was || ' -> ' || p_name || ': ' || fehler(SQLERRM) || ' (' || sek(t) || ', NLS ' || p_num || ')');
    END;
    numerisch(c_arbeit);
    schnappschuss(p_name, TRUE);
    RETURN erfolg;
  END;
  PROCEDURE loesche(p_name VARCHAR2) IS
  BEGIN
    BEGIN
      EXECUTE IMMEDIATE 'BEGIN ctx_cls.sa_drop_model(:1); END;' USING p_name;
      p('    SA_DROP_MODEL ' || p_name || ': ok');
    EXCEPTION WHEN OTHERS THEN
      p('    SA_DROP_MODEL ' || p_name || ': ' || fehler(SQLERRM));
    END;
    verschwunden;
    schnappschuss('nach Drop ' || p_name, TRUE);
  END;
  PROCEDURE versuch(p_kurz VARCHAR2, p_was VARCHAR2, p_name VARCHAR2, p_cattab VARCHAR2, p_catid VARCHAR2,
                    p_index VARCHAR2 DEFAULT c_b, p_pref VARCHAR2 DEFAULT NULL,
                    p_num VARCHAR2 DEFAULT c_arbeit, p_behalten BOOLEAN DEFAULT FALSE) IS
  BEGIN
    IF trainiere(p_kurz || ' ' || p_was, p_name, p_index, p_cattab, p_catid, p_pref, p_num) THEN
      zeile(p_kurz || ' ' || p_name || ' Test', p_index, p_klass => p_name, p_wo => c_en);
    END IF;
    IF NOT p_behalten THEN
      loesche(p_name);
    END IF;
  END;
BEGIN
  DELETE FROM ctxs_pruef_out WHERE n BETWEEN 2000 AND 2999;
  SELECT value INTO orig_num FROM nls_session_parameters WHERE parameter = 'NLS_NUMERIC_CHARACTERS';
  schnappschuss('Start', FALSE);
  p('F2b Pruefung 3 - SA_TRAIN_MODEL und Labels, ' || TO_CHAR(SYSDATE, 'YYYY-MM-DD HH24:MI:SS')
    || ', Sitzung NLS_NUMERIC_CHARACTERS=' || orig_num || ', gearbeitet wird mit ' || c_arbeit);
  numerisch(c_arbeit);
  -- B1 Doku-Schema aus der Tabelle (bleibt stehen) --------------------------
  ok := trainiere('B1 Doku-Schema 1/2/0 (Tabelle)', 'CTXS_PRUEF_SA_DOKU', c_b, c_kat, 'KATEGORIE');
  IF ok THEN
    zeile('B1 DOKU Testdokumente', c_b, p_klass => 'CTXS_PRUEF_SA_DOKU', p_wo => c_en);
    zeile('B1 DOKU Trainingsdokumente', c_b, p_klass => 'CTXS_PRUEF_SA_DOKU', p_rolle => 'TRAIN');
    zeile('B1 DOKU auf AUTO_LEXER-Index', c_a, p_klass => 'CTXS_PRUEF_SA_DOKU', p_wo => c_en);
    numerisch(orig_num);
    zeile('B1 DOKU mit Sitzungs-NLS ' || orig_num, c_b, p_klass => 'CTXS_PRUEF_SA_DOKU', p_wo => c_en);
    numerisch(c_arbeit);
  ELSE
    loesche('CTXS_PRUEF_SA_DOKU');
  END IF;
  -- B2..B8 Label-Varianten (Views aus Pruefung 1) ---------------------------
  versuch('B2', 'nur 1/2 ohne neutral (View)', 'CTXS_PRUEF_SA_K12',  'CTXS_PRUEF_SA_LBL_12',  'K');
  versuch('B3', 'vertauscht 2/1',              'CTXS_PRUEF_SA_K21',  'CTXS_PRUEF_SA_LBL_21',  'K');
  versuch('B4', 'positiv 1, negativ 0',        'CTXS_PRUEF_SA_K10',  'CTXS_PRUEF_SA_LBL_10',  'K');
  versuch('B5', 'positiv 1, negativ -1',       'CTXS_PRUEF_SA_KPM',  'CTXS_PRUEF_SA_LBL_PM',  'K');
  versuch('B6', '1/2 und neutral als 3',       'CTXS_PRUEF_SA_K123', 'CTXS_PRUEF_SA_LBL_123', 'K');
  versuch('B7', 'Text positive/negative',      'CTXS_PRUEF_SA_KTXT', 'CTXS_PRUEF_SA_LBL_TXT', 'K');
  versuch('B8', 'nur eine Klasse (alle 1)',    'CTXS_PRUEF_SA_K1',   'CTXS_PRUEF_SA_LBL_1',   'K');
  -- B9 Training auf dem AUTO_LEXER-Index ------------------------------------
  versuch('B9', 'Training auf AUTO_LEXER-Index', 'CTXS_PRUEF_SA_AUTO', c_kat, 'KATEGORIE', p_index => c_a);
  -- B10 eigene Preference ----------------------------------------------------
  BEGIN
    still(q'~BEGIN ctx_ddl.drop_preference('CTXS_PRUEF_SA_PREF'); END;~');
    ctx_ddl.create_preference('CTXS_PRUEF_SA_PREF', 'SENTIMENT_CLASSIFIER');
    ctx_ddl.set_attribute('CTXS_PRUEF_SA_PREF', 'MAX_FEATURES', '1000');
    ctx_ddl.set_attribute('CTXS_PRUEF_SA_PREF', 'NUM_ITERATIONS', '300');
    schnappschuss('Preference', TRUE);
    versuch('B10', 'mit Preference CTXS_PRUEF_SA_PREF', 'CTXS_PRUEF_SA_MITPREF', c_kat, 'KATEGORIE',
            p_pref => 'CTXS_PRUEF_SA_PREF', p_behalten => TRUE);
    zeile('B10 Name der Preference als clsfier_name', c_b, p_klass => 'CTXS_PRUEF_SA_PREF', p_wo => c_en);
    ctx_ddl.drop_preference('CTXS_PRUEF_SA_PREF');
    p('    Preference CTXS_PRUEF_SA_PREF entfernt');
    zeile('B10 MITPREF ohne Preference', c_b, p_klass => 'CTXS_PRUEF_SA_MITPREF', p_wo => c_en);
    loesche('CTXS_PRUEF_SA_MITPREF');
  EXCEPTION WHEN OTHERS THEN
    p('!!  B10: ' || fehler(SQLERRM));
  END;
  -- B11 Training mit Komma ---------------------------------------------------
  versuch('B11', 'Training mit Komma als Dezimalzeichen', 'CTXS_PRUEF_SA_KOMMA', c_kat, 'KATEGORIE', p_num => ',.');
  -- B12 Name schon vergeben --------------------------------------------------
  ok := trainiere('B12 Name schon vergeben (DOKU noch einmal)', 'CTXS_PRUEF_SA_DOKU', c_b, c_kat, 'KATEGORIE');
  zeile('B12 DOKU danach', c_b, p_klass => 'CTXS_PRUEF_SA_DOKU', p_wo => c_en);
  -- B13 Name mit 25 Byte -----------------------------------------------------
  versuch('B13', 'Name mit 25 Byte', 'CTXS_PRUEF_SA_ZULANG_1234', c_kat, 'KATEGORIE');
  -- Ende: was ist aus dieser Pruefung noch da (erwartet: CTXS_PRUEF_SA_DOKU) -
  numerisch(orig_num);
  DECLARE
    kk VARCHAR2(300);
    x  VARCHAR2(4000);
  BEGIN
    verschwunden;
    kk := bekannt.FIRST;
    WHILE kk IS NOT NULL LOOP
      IF bekannt(kk) = 'N' THEN
        x := SUBSTR(x || ', ' || kk, 1, 3800);
      END IF;
      kk := bekannt.NEXT(kk);
    END LOOP;
    p('Ende - aus dieser Pruefung noch vorhanden: ' || NVL(SUBSTR(x, 3), '(nichts)'));
  END;
  COMMIT;
  dbms_output.put_line('Pruefung 3 fertig: ' || (zn - 2000) || ' Zeilen in CTXS_PRUEF_OUT (N ab 2001).');
EXCEPTION WHEN OTHERS THEN
  p('ABBRUCH: ' || fehler(SQLERRM) || ' ' || fehler(dbms_utility.format_error_backtrace));
  BEGIN numerisch(orig_num); EXCEPTION WHEN OTHERS THEN NULL; END;
  COMMIT;
  RAISE;
END;
/

SELECT n, txt FROM ctxs_pruef_out WHERE n BETWEEN 2000 AND 2999 ORDER BY n;
