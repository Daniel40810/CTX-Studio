-- =====================================================================
-- CTX Studio Deluxe - Stufe G0 (Dashboard), Prüfung 4, Sitzung A
-- ---------------------------------------------------------------------
--   1. EST-Auswertungen mit vollem Fehlerstapel (fehlende Rechte oder anderes?)
--   2. Query-Log in Sitzung A: QUERY_LOG_SUMMARY vor, während und nach dem
--      Loggen, mit/ohne Treffer, seltenste, alle Indizes; merkt sich die
--      Trace-Datei in CTXS_PRUEF_DB_MERK für Sitzung B
--   3. Woher die 7,6 s der Übersicht kommen: Belegung je Index, $I zählen,
--      Fehler zählen, eine Sammelabfrage für alle Indizes, INDEX_SIZE je Index
--   4. INDEX_STATS, INDEX_SIZE und $I auf CONTEXT2, CTXCAT, CTXRULE
--   5. Testfehler: CTXRULE-Index CTXS_PRUEF_DB_RX mit absichtlich falschen
--      Regeln, nach 2 s eine weitere falsche Regel per SYNC - landen beide
--      mit Zeitstempel in CTX_USER_INDEX_ERRORS?
-- Legt an: CTXS_PRUEF_DB_MERK, CTXS_PRUEF_DB_REGEL, CTXS_PRUEF_DB_RX
-- (entfernt mit 04_aufraeumen.sql). Kann wiederholt werden.
-- =====================================================================
DECLARE
  TYPE t_v IS TABLE OF VARCHAR2(128);
  TYPE t_n IS TABLE OF NUMBER;
  q     ctx_report.query_table;
  vi    t_v;
  vb    t_n;
  vc    t_n;
  n     NUMBER;
  n1    NUMBER;
  n2    NUMBER;
  summe NUMBER;
  fehl  NUMBER;
  t     NUMBER;
  v     VARCHAR2(4000);
  c     CLOB;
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
  PROCEDURE zeilen(s VARCHAR2, pre VARCHAR2) IS
    rest VARCHAR2(32767) := s;
    k    NUMBER;
  BEGIN
    WHILE rest IS NOT NULL LOOP
      k := INSTR(rest, CHR(10));
      IF k = 0 THEN
        p(pre || rest);
        rest := NULL;
      ELSE
        IF k > 1 THEN
          p(pre || SUBSTR(rest, 1, k - 1));
        END IF;
        rest := SUBSTR(rest, k + 1);
      END IF;
    END LOOP;
  END;
  PROCEDURE x(p_was VARCHAR2, p_stmt VARCHAR2) IS
  BEGIN
    EXECUTE IMMEDIATE p_stmt;
    p('ok  ' || p_was);
  EXCEPTION WHEN OTHERS THEN
    p('--  ' || p_was || ': ' || SUBSTR(REPLACE(SQLERRM, CHR(10), ' / '), 1, 200));
  END;
  PROCEDURE est(p_typ VARCHAR2, p_fmt VARCHAR2) IS
    r CLOB;
  BEGIN
    ctx_report.index_stats(index_name => 'CTXS_PRUEF_DB_IX', report => r, list_size => 10,
                           report_format => p_fmt, stat_type => p_typ);
    p(RPAD(p_typ || ' ' || p_fmt, 30) || 'ok: ' || REPLACE(dbms_lob.substr(r, 400, 1), CHR(10), ' '));
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(p_typ || ' ' || p_fmt, 30) || 'Fehler, voller Stapel:');
    zeilen(dbms_utility.format_error_stack, '      ');
    zeilen(dbms_utility.format_error_backtrace, '      bt: ');
  END;
  PROCEDURE frage(p_q VARCHAR2, p_mal NUMBER) IS
  BEGIN
    FOR k IN 1 .. p_mal LOOP
      EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM ctxs_pruef_db WHERE CONTAINS(text, :1) > 0' INTO n USING p_q;
    END LOOP;
    p('  Abfrage ' || RPAD(p_q, 14) || LPAD(p_mal, 2) || 'x  ' || LPAD(n, 3) || ' Treffer');
  EXCEPTION WHEN OTHERS THEN
    p('  Abfrage ' || RPAD(p_q, 14) || '-- ' || SQLERRM);
  END;
  PROCEDURE summary(was VARCHAR2, p_hit BOOLEAN, p_most BOOLEAN, p_log VARCHAR2, p_ix VARCHAR2) IS
  BEGIN
    q.DELETE;
    ctx_report.query_log_summary(logfile => p_log, indexname => p_ix, result_table => q,
                                 row_num => 10, most_freq => p_most, has_hit => p_hit);
    p(RPAD(was, 52) || q.COUNT || ' Zeilen');
    FOR k IN 1 .. q.COUNT LOOP
      p('      ' || LPAD(q(k).times, 4) || 'x  ' || q(k).query);
    END LOOP;
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(was, 52) || REPLACE(SQLERRM, CHR(10), ' / '));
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
  PROCEDURE stats_kurz(p_ix VARCHAR2) IS
    r  CLOB;
    t0 NUMBER := dbms_utility.get_time;
    s  VARCHAR2(4000);
  BEGIN
    ctx_report.index_stats(index_name => p_ix, report => r, list_size => 5, report_format => 'XML');
    FOR y IN (SELECT z.nm, z.val
                FROM XMLTABLE('//STAT_STATISTIC' PASSING XMLTYPE(r)
                       COLUMNS nm VARCHAR2(200) PATH '@NAME', val VARCHAR2(200) PATH '.') z
               WHERE z.nm IN ('indexed documents', 'allocated docids', '$I rows', 'unique tokens',
                              'estimated row fragmentation', 'garbage docids')) LOOP
      s := s || y.nm || ' = ' || y.val || '; ';
    END LOOP;
    p('    INDEX_STATS ok, ' || ms(t0) || ' ms: ' || s);
  EXCEPTION WHEN OTHERS THEN
    p('    INDEX_STATS: ' || REPLACE(SQLERRM, CHR(10), ' / '));
  END;
  PROCEDURE size_kurz(p_ix VARCHAR2) IS
    r  CLOB;
    t0 NUMBER := dbms_utility.get_time;
  BEGIN
    ctx_report.index_size(index_name => p_ix, report => r, report_format => 'XML');
    SELECT COUNT(*) INTO n2 FROM XMLTABLE('//SIZE_OBJECT' PASSING XMLTYPE(r));
    p('    INDEX_SIZE ok, ' || ms(t0) || ' ms, ' || n2 || ' Objekte');
  EXCEPTION WHEN OTHERS THEN
    p('    INDEX_SIZE: ' || REPLACE(SQLERRM, CHR(10), ' / '));
  END;
  PROCEDURE fehler_liste IS
  BEGIN
    FOR e IN (SELECT err_timestamp, err_textkey, err_text FROM ctx_user_index_errors
               WHERE err_index_name = 'CTXS_PRUEF_DB_RX' ORDER BY err_timestamp, err_textkey) LOOP
      p('    ' || TO_CHAR(e.err_timestamp, 'YYYY-MM-DD HH24:MI:SS') || '  ' || RPAD(e.err_textkey, 20)
        || SUBSTR(REPLACE(e.err_text, CHR(10), ' / '), 1, 160));
    END LOOP;
  END;
BEGIN
  -- 1. EST mit vollem Fehlerstapel -----------------------------------------
  titel('1. EST-Auswertungen mit vollem Fehlerstapel');
  SELECT idx_query_stats_enabled INTO v FROM ctx_user_indexes WHERE idx_name = 'CTXS_PRUEF_DB_IX';
  p('IDX_QUERY_STATS_ENABLED = ' || v);
  est('EST_FRAG_STATS', 'XML');
  est('EST_FRAG_STATS', 'TEXT');
  est('EST_FREQUENT_TOKENS', 'XML');
  est('EST_SLOWEST_QUERIES', 'XML');
  -- 2. Query-Log in Sitzung A ----------------------------------------------
  titel('2. Query-Log in Sitzung A');
  BEGIN
    EXECUTE IMMEDIATE 'SELECT value FROM v$diag_info WHERE name = ''Default Trace File''' INTO v;
  EXCEPTION WHEN OTHERS THEN
    v := '(' || SQLERRM || ')';
  END;
  p('Sitzung A: SID ' || SYS_CONTEXT('USERENV', 'SID') || ', Trace ' || v);
  BEGIN
    EXECUTE IMMEDIATE 'CREATE TABLE ctxs_pruef_db_merk (k VARCHAR2(30), v VARCHAR2(400))';
  EXCEPTION WHEN OTHERS THEN
    NULL;   -- gibt es schon
  END;
  EXECUTE IMMEDIATE 'DELETE FROM ctxs_pruef_db_merk';
  EXECUTE IMMEDIATE 'INSERT INTO ctxs_pruef_db_merk (k, v) VALUES (''TRACE_A'', :1)' USING v;
  COMMIT;
  summary('vor START_QUERY_LOG, mit Treffern', TRUE, TRUE, 'ctxs_pruef_a', 'CTXS_PRUEF_DB_IX');
  ctx_output.start_query_log('ctxs_pruef_a');
  p('START_QUERY_LOG ok, LOGFILENAME ' || ctx_output.logfilename);
  frage('Leuchtturm', 2);
  frage('Gibtsnicht', 1);
  summary('waehrend des Loggens, mit Treffern', TRUE, TRUE, 'ctxs_pruef_a', 'CTXS_PRUEF_DB_IX');
  frage('Mole', 1);
  ctx_output.end_query_log;
  p('END_QUERY_LOG ok');
  summary('nach END, mit Treffern (erwartet Leuchtturm 2, Mole 1)', TRUE, TRUE, 'ctxs_pruef_a', 'CTXS_PRUEF_DB_IX');
  summary('nach END, ohne Treffer (erwartet Gibtsnicht 1)', FALSE, TRUE, 'ctxs_pruef_a', 'CTXS_PRUEF_DB_IX');
  summary('nach END, seltenste mit Treffern', TRUE, FALSE, 'ctxs_pruef_a', 'CTXS_PRUEF_DB_IX');
  summary('nach END, alle Indizes (indexname NULL)', TRUE, TRUE, 'ctxs_pruef_a', NULL);
  summary('nach END, anderer Logname', TRUE, TRUE, 'irgendwas', 'CTXS_PRUEF_DB_IX');
  -- 3. Dauer der Übersicht -------------------------------------------------
  titel('3. Woher die 7,6 s der Uebersicht kommen');
  t := dbms_utility.get_time;
  summe := 0;
  n := 0;
  FOR i IN (SELECT idx_name FROM ctx_user_indexes
             WHERE idx_name NOT LIKE 'DR$%$RS' AND idx_name NOT LIKE 'CTXS\_TEST%' ESCAPE '\') LOOP
    summe := summe + segmente(i.idx_name);
    n := n + 1;
  END LOOP;
  p('a) Belegung je Index (4 Unterabfragen):   ' || LPAD(ms(t), 6) || ' ms fuer ' || n || ' Indizes, '
    || ROUND(summe / 1024) || ' KB');
  t := dbms_utility.get_time;
  FOR i IN (SELECT idx_name FROM ctx_user_indexes
             WHERE idx_name NOT LIKE 'DR$%$RS' AND idx_name NOT LIKE 'CTXS\_TEST%' ESCAPE '\') LOOP
    BEGIN
      EXECUTE IMMEDIATE 'SELECT COUNT(*), COUNT(DISTINCT token_text || ''|'' || token_type) FROM "DR$' || i.idx_name || '$I"'
        INTO n1, n2;
    EXCEPTION WHEN OTHERS THEN
      NULL;
    END;
  END LOOP;
  p('b) $I zaehlen je Index:                   ' || LPAD(ms(t), 6) || ' ms');
  t := dbms_utility.get_time;
  FOR i IN (SELECT idx_name FROM ctx_user_indexes
             WHERE idx_name NOT LIKE 'DR$%$RS' AND idx_name NOT LIKE 'CTXS\_TEST%' ESCAPE '\') LOOP
    SELECT COUNT(*) INTO n1 FROM ctx_user_index_errors WHERE err_index_name = i.idx_name;
  END LOOP;
  p('c) Fehler zaehlen je Index:               ' || LPAD(ms(t), 6) || ' ms');
  t := dbms_utility.get_time;
  SELECT REGEXP_SUBSTR(seg.tab, '^DR\$(.+)\$[A-Z]+$', 1, 1, NULL, 1), SUM(seg.bytes), COUNT(*)
    BULK COLLECT INTO vi, vb, vc
    FROM (SELECT s.bytes, COALESCE(i.table_name, l1.table_name, l2.table_name, s.segment_name) tab
            FROM user_segments s
            LEFT JOIN user_indexes i ON i.index_name = s.segment_name
            LEFT JOIN user_lobs l1 ON l1.segment_name = s.segment_name
            LEFT JOIN user_lobs l2 ON l2.index_name = s.segment_name) seg
   WHERE seg.tab LIKE 'DR$%'
   GROUP BY REGEXP_SUBSTR(seg.tab, '^DR\$(.+)\$[A-Z]+$', 1, 1, NULL, 1)
   ORDER BY 1;
  p('d) eine Sammelabfrage fuer alle Indizes:  ' || LPAD(ms(t), 6) || ' ms, ' || vi.COUNT || ' Indizes');
  summe := 0;
  fehl := 0;
  FOR k IN 1 .. vi.COUNT LOOP
    summe := summe + vb(k);
    n1 := segmente(vi(k));
    IF n1 <> vb(k) THEN
      fehl := fehl + 1;
      p('     abweichend: ' || RPAD(NVL(vi(k), '(ohne Namen)'), 34) || ROUND(vb(k) / 1024) || ' KB gegen einzeln '
        || ROUND(n1 / 1024) || ' KB');
    END IF;
  END LOOP;
  p('   Summe ' || ROUND(summe / 1024) || ' KB, Abweichungen gegen a): ' || fehl);
  FOR k IN 1 .. LEAST(vi.COUNT, 40) LOOP
    p('     ' || RPAD(NVL(vi(k), '(ohne Namen)'), 34) || LPAD(ROUND(vb(k) / 1024), 7) || ' KB  ' || LPAD(vc(k), 3) || ' Segmente');
  END LOOP;
  t := dbms_utility.get_time;
  n := 0;
  fehl := 0;
  FOR i IN (SELECT idx_name FROM ctx_user_indexes
             WHERE idx_name NOT LIKE 'DR$%$RS' AND idx_name NOT LIKE 'CTXS\_TEST%' ESCAPE '\') LOOP
    BEGIN
      c := ctx_report.index_size(i.idx_name, NULL, 'XML');
      n := n + 1;
    EXCEPTION WHEN OTHERS THEN
      fehl := fehl + 1;
    END;
  END LOOP;
  p('e) INDEX_SIZE je Index:                   ' || LPAD(ms(t), 6) || ' ms, ' || n || ' ok, ' || fehl || ' Fehler');
  -- 4. Andere Index-Typen --------------------------------------------------
  titel('4. INDEX_STATS, INDEX_SIZE und $I auf CONTEXT2, CTXCAT, CTXRULE');
  FOR i IN (SELECT idx_name, idx_type FROM ctx_user_indexes
             WHERE idx_type <> 'CONTEXT' AND idx_name NOT LIKE 'DR$%$RS' AND idx_name NOT LIKE 'CTXS\_PRUEF\_DB%' ESCAPE '\'
             ORDER BY idx_type, idx_name) LOOP
    p(i.idx_name || ' (' || i.idx_type || ')');
    v := NULL;
    FOR tb IN (SELECT table_name FROM user_tables
                WHERE SUBSTR(table_name, 1, LENGTH(i.idx_name) + 4) = 'DR$' || i.idx_name || '$' ORDER BY 1) LOOP
      v := v || SUBSTR(tb.table_name, LENGTH(i.idx_name) + 4) || ' ';
    END LOOP;
    p('    Tabellen: ' || NVL(v, '(keine)'));
    BEGIN
      EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM "DR$' || i.idx_name || '$I"' INTO n1;
      p('    $I: ' || n1 || ' Zeilen');
    EXCEPTION WHEN OTHERS THEN
      p('    $I: ' || SQLERRM);
    END;
    stats_kurz(i.idx_name);
    size_kurz(i.idx_name);
  END LOOP;
  -- 5. Testfehler ----------------------------------------------------------
  titel('5. Testfehler fuer den Fehler-Trend (CTXRULE mit falschen Regeln)');
  x('alten Testindex entfernen (falls da)', 'DROP INDEX ctxs_pruef_db_rx FORCE');
  x('alte Regeltabelle entfernen (falls da)', 'DROP TABLE ctxs_pruef_db_regel PURGE');
  EXECUTE IMMEDIATE 'CREATE TABLE ctxs_pruef_db_regel (id NUMBER CONSTRAINT ctxs_pruef_db_regel_pk PRIMARY KEY, '
                 || 'kat VARCHAR2(30), regel VARCHAR2(400))';
  EXECUTE IMMEDIATE q'[INSERT INTO ctxs_pruef_db_regel VALUES (1, 'faehre', 'Faehre')]';
  EXECUTE IMMEDIATE q'[INSERT INTO ctxs_pruef_db_regel VALUES (2, 'hafen', 'Hafen')]';
  EXECUTE IMMEDIATE q'[INSERT INTO ctxs_pruef_db_regel VALUES (3, 'kaputt1', 'ABOUT(')]';
  EXECUTE IMMEDIATE q'[INSERT INTO ctxs_pruef_db_regel VALUES (4, 'kaputt2', 'Faehre AND')]';
  EXECUTE IMMEDIATE q'[INSERT INTO ctxs_pruef_db_regel VALUES (5, 'kaputt3', 'NEAR((Faehre, Hafen)')]';
  COMMIT;
  x('CREATE INDEX ctxs_pruef_db_rx (CTXRULE, 2 gute und 3 falsche Regeln)',
    'CREATE INDEX ctxs_pruef_db_rx ON ctxs_pruef_db_regel (regel) INDEXTYPE IS ctxsys.ctxrule');
  p('  Fehler nach CREATE INDEX:');
  fehler_liste;
  BEGIN
    dbms_session.sleep(2);
  EXCEPTION WHEN OTHERS THEN
    p('  (dbms_session.sleep: ' || SQLERRM || ')');
  END;
  EXECUTE IMMEDIATE q'[INSERT INTO ctxs_pruef_db_regel VALUES (6, 'kaputt4', '"offen')]';
  EXECUTE IMMEDIATE q'[INSERT INTO ctxs_pruef_db_regel VALUES (7, 'leuchtturm', 'Leuchtturm')]';
  COMMIT;
  x('SYNC mit 1 guten und 1 falschen Regel', 'BEGIN ctx_ddl.sync_index(''CTXS_PRUEF_DB_RX''); END;');
  p('  Fehler nach SYNC:');
  fehler_liste;
  BEGIN
    EXECUTE IMMEDIATE q'[SELECT COUNT(*) FROM ctxs_pruef_db_regel WHERE MATCHES(regel, 'Die Faehre im Hafen am Leuchtturm') > 0]'
      INTO n;
    p('  MATCHES auf "Die Faehre im Hafen am Leuchtturm": ' || n || ' Regeln greifen (erwartet 3)');
  EXCEPTION WHEN OTHERS THEN
    p('  MATCHES: ' || SQLERRM);
  END;
  FOR e IN (SELECT err_index_name, TRUNC(err_timestamp, 'MI') minu, COUNT(*) anz FROM ctx_user_index_errors
             GROUP BY err_index_name, TRUNC(err_timestamp, 'MI') ORDER BY 2, 1) LOOP
    p('  Trend-Grundlage: ' || TO_CHAR(e.minu, 'YYYY-MM-DD HH24:MI') || '  ' || RPAD(e.err_index_name, 24) || e.anz);
  END LOOP;
  p(' ');
  p('Sitzung A fertig.');
END;
/
