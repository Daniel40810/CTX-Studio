-- =====================================================================
-- CTX Studio Deluxe - Stufe G0 (Dashboard), Prüfung 2 von 3
-- Berichte: was das Dashboard woher bekommt und wie lange es dauert
-- ---------------------------------------------------------------------
--   A. Spalten von CTX_USER_INDEXES / CTX_USER_INDEX_ERRORS (für die
--      Übersicht und die Ampel), alle Werte des Testindex
--   B. Übersicht aller eigenen Indizes mit DocIDs, $I-Zeilen, Tokens,
--      Belegung laut USER_SEGMENTS und Fehlern - so, wie G1 sie laden
--      würde, mit Dauer; ermittelt den größten eigenen CONTEXT-Index
--   C. CTX_REPORT.INDEX_SIZE als XML (Aufbau) gegen USER_SEGMENTS
--   D. CTX_REPORT.INDEX_STATS als XML (Aufbau) und Text für den Testindex,
--      für den größten Index als XML mit und ohne frag_stats (Dauer)
--   E. Tokens direkt aus DR$...$I - gegen INDEX_STATS und gegen die
--      erwarteten Zahlen aus Prüfung 1 (zählt $I die Garbage mit?)
--   F. Fehler je Tag und Index (Grundlage des Fehler-Trends)
-- Nur lesend. Voraussetzung: Prüfung 1 (CTXS_PRUEF_DB_IX).
-- =====================================================================
DECLARE
  v_ix    VARCHAR2(128);
  v_max   NUMBER := -1;
  v_tok   NUMBER;
  v_rows  NUMBER;
  v_bytes NUMBER;
  v_t     NUMBER;
  v_c     CLOB;
  v_cur   SYS_REFCURSOR;
  v_a     VARCHAR2(4000);
  v_b     NUMBER;
  v_n1    NUMBER;
  v_n2    NUMBER;
  v_d1    DATE;
  v_d2    DATE;
  PROCEDURE p(s VARCHAR2) IS
  BEGIN
    dbms_output.put_line(s);
  END;
  PROCEDURE titel(s VARCHAR2) IS
  BEGIN
    p(' ');
    p('=== ' || s);
  END;
  FUNCTION ms(t0 NUMBER) RETURN NUMBER IS
  BEGIN
    RETURN (dbms_utility.get_time - t0) * 10;
  END;
  PROCEDURE zeige(c CLOB, p_max NUMBER) IS
    pos NUMBER := 1;
    nl  NUMBER;
    len NUMBER := NVL(dbms_lob.getlength(c), 0);
    z   NUMBER := 0;
    s   VARCHAR2(32767);
  BEGIN
    WHILE pos <= len AND z < p_max LOOP
      nl := dbms_lob.instr(c, CHR(10), pos);
      IF nl = 0 OR nl - pos > 2000 THEN
        s := dbms_lob.substr(c, LEAST(2000, len - pos + 1), pos);
        pos := pos + LENGTH(s);
      ELSE
        s := dbms_lob.substr(c, nl - pos, pos);
        pos := nl + 1;
      END IF;
      p('  | ' || RTRIM(s, CHR(13)));
      z := z + 1;
    END LOOP;
    IF pos <= len THEN
      p('  | ... (' || (len - pos + 1) || ' Zeichen mehr)');
    END IF;
  END;
  PROCEDURE tags(c CLOB) IS
  BEGIN
    p('  Elemente:');
    FOR x IN (SELECT t.nm, COUNT(*) anz
                FROM XMLTABLE('//*' PASSING XMLTYPE(c) COLUMNS nm VARCHAR2(200) PATH 'local-name(.)') t
               GROUP BY t.nm ORDER BY 1) LOOP
      p('    ' || RPAD(x.nm, 34) || x.anz);
    END LOOP;
    p('  Benannte Elemente (Attribut NAME):');
    FOR x IN (SELECT t.el, t.nm, COUNT(*) anz
                FROM XMLTABLE('//*[@NAME]' PASSING XMLTYPE(c)
                       COLUMNS el VARCHAR2(200) PATH 'local-name(.)', nm VARCHAR2(400) PATH '@NAME') t
               GROUP BY t.el, t.nm ORDER BY 1, 2) LOOP
      p('    ' || RPAD(x.el, 30) || RPAD('"' || x.nm || '"', 50) || x.anz || 'x');
    END LOOP;
  EXCEPTION WHEN OTHERS THEN
    p('  -- XML nicht lesbar: ' || SQLERRM);
  END;
  PROCEDURE frei(c IN OUT CLOB) IS
  BEGIN
    IF c IS NOT NULL AND dbms_lob.istemporary(c) = 1 THEN
      dbms_lob.freetemporary(c);
    END IF;
  END;
  PROCEDURE stats(p_ix VARCHAR2, p_frag BOOLEAN, p_fmt VARCHAR2, p_zeilen NUMBER) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    ctx_report.index_stats(index_name => p_ix, report => c, frag_stats => p_frag,
                           list_size => 20, report_format => p_fmt);
    p('INDEX_STATS ' || p_ix || ', frag_stats ' || CASE WHEN p_frag THEN 'TRUE' ELSE 'FALSE' END
      || ', ' || p_fmt || ': ' || ms(t) || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
    IF p_fmt = 'XML' THEN
      tags(c);
    END IF;
    IF p_zeilen > 0 THEN
      zeige(c, p_zeilen);
    END IF;
    frei(c);
  EXCEPTION WHEN OTHERS THEN
    p('INDEX_STATS ' || p_ix || ': ' || SQLERRM);
  END;
  PROCEDURE groesse(p_ix VARCHAR2, p_zeilen NUMBER) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    ctx_report.index_size(index_name => p_ix, report => c, report_format => 'XML');
    p('INDEX_SIZE ' || p_ix || ', XML: ' || ms(t) || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
    tags(c);
    IF p_zeilen > 0 THEN
      zeige(c, p_zeilen);
    END IF;
    frei(c);
  EXCEPTION WHEN OTHERS THEN
    p('INDEX_SIZE ' || p_ix || ': ' || SQLERRM);
  END;
  FUNCTION segmente(p_ix VARCHAR2) RETURN NUMBER IS
    pre VARCHAR2(140) := 'DR$' || p_ix || '$';
    b   NUMBER;
  BEGIN
    SELECT NVL(SUM(s.bytes), 0) INTO b FROM user_segments s
     WHERE SUBSTR(s.segment_name, 1, LENGTH(pre)) = pre
        OR s.segment_name IN (SELECT x.index_name FROM user_indexes x WHERE SUBSTR(x.table_name, 1, LENGTH(pre)) = pre)
        OR s.segment_name IN (SELECT l.segment_name FROM user_lobs l WHERE SUBSTR(l.table_name, 1, LENGTH(pre)) = pre)
        OR s.segment_name IN (SELECT l.index_name FROM user_lobs l WHERE SUBSTR(l.table_name, 1, LENGTH(pre)) = pre);
    RETURN b;
  END;
  PROCEDURE tokens(p_ix VARCHAR2, p_n NUMBER) IS
    t   NUMBER := dbms_utility.get_time;
    tab VARCHAR2(200) := '"DR$' || p_ix || '$I"';
  BEGIN
    OPEN v_cur FOR 'SELECT token_text, token_type, COUNT(*), SUM(token_count) FROM ' || tab
                || ' GROUP BY token_text, token_type ORDER BY 4 DESC, 1 FETCH FIRST ' || p_n || ' ROWS ONLY';
    p('  ' || RPAD('TOKEN', 30) || RPAD('TYP', 5) || LPAD('ZEILEN', 8) || LPAD('SUMME TOKEN_COUNT', 19));
    LOOP
      FETCH v_cur INTO v_a, v_n1, v_rows, v_b;
      EXIT WHEN v_cur%NOTFOUND;
      p('  ' || RPAD(v_a, 30) || RPAD(v_n1, 5) || LPAD(v_rows, 8) || LPAD(v_b, 19));
    END LOOP;
    CLOSE v_cur;
    OPEN v_cur FOR 'SELECT token_type, COUNT(DISTINCT token_text), COUNT(*), SUM(token_count) FROM ' || tab
                || ' GROUP BY token_type ORDER BY 1';
    p('  Je Token-Typ:  TYP  TOKENS  ZEILEN  SUMME TOKEN_COUNT');
    LOOP
      FETCH v_cur INTO v_n1, v_n2, v_rows, v_b;
      EXIT WHEN v_cur%NOTFOUND;
      p('                ' || RPAD(v_n1, 5) || LPAD(v_n2, 6) || LPAD(v_rows, 8) || LPAD(v_b, 19));
    END LOOP;
    CLOSE v_cur;
    p('  (' || ms(t) || ' ms)');
  EXCEPTION WHEN OTHERS THEN
    IF v_cur%ISOPEN THEN
      CLOSE v_cur;
    END IF;
    p('  -- ' || SQLERRM);
  END;
BEGIN
  -- A. Spalten der Views ---------------------------------------------------
  titel('A. Spalten von CTX_USER_INDEXES und CTX_USER_INDEX_ERRORS');
  FOR v IN (SELECT table_name, column_name, data_type FROM all_tab_columns
             WHERE owner = 'CTXSYS' AND table_name IN ('CTX_USER_INDEXES', 'CTX_USER_INDEX_ERRORS')
             ORDER BY table_name, column_id) LOOP
    p('  ' || RPAD(v.table_name, 24) || RPAD(v.column_name, 32) || v.data_type);
  END LOOP;
  BEGIN
    v_c := dbms_xmlgen.getxml('SELECT * FROM ctx_user_indexes WHERE idx_name = ''CTXS_PRUEF_DB_IX''');
    p('  Werte fuer CTXS_PRUEF_DB_IX:');
    zeige(v_c, 120);
  EXCEPTION WHEN OTHERS THEN
    p('  -- ' || SQLERRM);
  END;
  -- B. Übersicht aller eigenen Indizes -------------------------------------
  titel('B. Uebersicht aller eigenen Indizes (so, wie G1 sie laden wuerde)');
  v_t := dbms_utility.get_time;
  p('  ' || RPAD('INDEX', 32) || RPAD('TYP', 10) || LPAD('DOCIDS', 8) || LPAD('$I-ZEILEN', 11) || LPAD('TOKENS', 9)
    || LPAD('KB', 9) || LPAD('FEHLER', 8));
  FOR i IN (SELECT idx_name, idx_type, idx_docid_count FROM ctx_user_indexes
             WHERE idx_name NOT LIKE 'DR$%$RS' AND idx_name NOT LIKE 'CTXS\_TEST%' ESCAPE '\'
             ORDER BY idx_name) LOOP
    v_rows := NULL;
    v_tok := NULL;
    BEGIN
      EXECUTE IMMEDIATE 'SELECT COUNT(*), COUNT(DISTINCT token_text || ''|'' || token_type) FROM "DR$' || i.idx_name || '$I"'
        INTO v_rows, v_tok;
    EXCEPTION WHEN OTHERS THEN
      NULL;   -- Policy, partitioniert oder ohne $I
    END;
    v_bytes := segmente(i.idx_name);
    SELECT COUNT(*) INTO v_n1 FROM ctx_user_index_errors WHERE err_index_name = i.idx_name;
    p('  ' || RPAD(i.idx_name, 32) || RPAD(NVL(i.idx_type, '-'), 10) || LPAD(NVL(TO_CHAR(i.idx_docid_count), '-'), 8)
      || LPAD(NVL(TO_CHAR(v_rows), '-'), 11) || LPAD(NVL(TO_CHAR(v_tok), '-'), 9) || LPAD(ROUND(v_bytes / 1024), 9)
      || LPAD(v_n1, 8));
    IF i.idx_type = 'CONTEXT' AND i.idx_name <> 'CTXS_PRUEF_DB_IX' AND NVL(v_rows, -1) > v_max THEN
      v_max := v_rows;
      v_ix := i.idx_name;
    END IF;
  END LOOP;
  p('  Dauer der Uebersicht: ' || ms(v_t) || ' ms');
  p('  Groesster eigener CONTEXT-Index: ' || NVL(v_ix, '(keiner)') || ' mit ' || v_max || ' $I-Zeilen');
  -- C. INDEX_SIZE ----------------------------------------------------------
  titel('C. INDEX_SIZE als XML gegen USER_SEGMENTS');
  groesse('CTXS_PRUEF_DB_IX', 200);
  p('  USER_SEGMENTS fuer CTXS_PRUEF_DB_IX: ' || ROUND(segmente('CTXS_PRUEF_DB_IX') / 1024) || ' KB');
  IF v_ix IS NOT NULL THEN
    groesse(v_ix, 0);
    p('  USER_SEGMENTS fuer ' || v_ix || ': ' || ROUND(segmente(v_ix) / 1024) || ' KB');
  END IF;
  -- D. INDEX_STATS ---------------------------------------------------------
  titel('D. INDEX_STATS: Testindex als XML und Text, groesster Index als XML mit und ohne frag_stats');
  stats('CTXS_PRUEF_DB_IX', TRUE, 'XML', 400);
  stats('CTXS_PRUEF_DB_IX', TRUE, 'TEXT', 200);
  IF v_ix IS NOT NULL THEN
    stats(v_ix, TRUE, 'XML', 150);
    stats(v_ix, FALSE, 'XML', 0);
  END IF;
  -- E. $I direkt -----------------------------------------------------------
  titel('E. Tokens direkt aus DR$...$I');
  p('  Erwartet fuer CTXS_PRUEF_DB_IX (lebend / Eintraege in $I): DOKUMENT, KUESTE, MOLE 37 / 41;');
  p('  FAEHRE 27 / 31; HAFEN 12 / 13; LEUCHTTURM 8 / 8; STURM 1 / 1');
  tokens('CTXS_PRUEF_DB_IX', 12);
  BEGIN
    EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM "DR$CTXS_PRUEF_DB_IX$K"' INTO v_n1;
    EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM "DR$CTXS_PRUEF_DB_IX$N"' INTO v_n2;
    p('  $K: ' || v_n1 || ' Zeilen, $N (geloeschte DocIDs bis zum Optimieren): ' || v_n2 || ' Zeilen');
  EXCEPTION WHEN OTHERS THEN
    p('  -- ' || SQLERRM);
  END;
  IF v_ix IS NOT NULL THEN
    p('  ' || v_ix || ':');
    tokens(v_ix, 10);
  END IF;
  -- F. Fehler je Tag -------------------------------------------------------
  titel('F. Fehler je Tag und Index (CTX_USER_INDEX_ERRORS)');
  SELECT COUNT(*), MIN(err_timestamp), MAX(err_timestamp) INTO v_n1, v_d1, v_d2 FROM ctx_user_index_errors;
  p('  Insgesamt ' || v_n1 || ' Fehler, ' || TO_CHAR(v_d1, 'YYYY-MM-DD HH24:MI') || ' bis ' || TO_CHAR(v_d2, 'YYYY-MM-DD HH24:MI'));
  FOR e IN (SELECT err_index_name, TRUNC(err_timestamp) tag, COUNT(*) anz FROM ctx_user_index_errors
             GROUP BY err_index_name, TRUNC(err_timestamp)
             ORDER BY 2 DESC, 1 FETCH FIRST 30 ROWS ONLY) LOOP
    p('  ' || TO_CHAR(e.tag, 'YYYY-MM-DD') || '  ' || RPAD(e.err_index_name, 32) || LPAD(e.anz, 6));
  END LOOP;
  p(' ');
  p('Pruefung 2 fertig.');
END;
/
