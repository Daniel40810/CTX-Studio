-- =====================================================================
-- CTX Studio Deluxe - Stufe G0 (Dashboard), Prüfung 3 von 3
-- Query-Statistik (CTX_OUTPUT.ENABLE_QUERY_STATS) und Query-Log
-- ---------------------------------------------------------------------
-- Block 1: Query-Statistik auf dem Testindex CTXS_PRUEF_DB_IX
--   1. IDX_QUERY_STATS_ENABLED vorher
--   2. ENABLE_QUERY_STATS als CTX_DEMO erlaubt? Zweiter Aufruf (Fehler laut Doku)
--   3. Abfragen mit bekannter Häufigkeit (Faehre 5x, Hafen 3x, ... ohne Treffer 2x)
--   4. INDEX_STATS mit stat_type EST_FRAG_STATS, EST_FREQUENT_TOKENS,
--      EST_TOKENS_TO_OPTIMIZE, EST_SLOWEST_QUERIES (laut Doku nur mit Rechten
--      auf ctxsys.dr$freqtoks / dr$slowqrys) - welcher Fehler ohne?
--   5. Sieht CTX_DEMO die beiden CTXSYS-Tabellen, gibt es Rechte darauf?
-- Block 2: Query-Log
--   START_QUERY_LOG / END_QUERY_LOG, LOGFILENAME, QUERY_LOG_SUMMARY (laut
--   Doku nur als CTXSYS) und ob die Trace-Datei per V$DIAG_INFO sichtbar ist.
-- Ändert nur den Testindex (Query-Statistik bleibt an, bis
-- 04_aufraeumen.sql sie ausschaltet). Kann wiederholt werden, z. B. nach
-- 05_rechte_als_dba.sql - dann meldet Schritt 2 "schon eingeschaltet".
-- =====================================================================
DECLARE
  v_en VARCHAR2(10);
  n    NUMBER;
  PROCEDURE p(s VARCHAR2) IS
  BEGIN
    dbms_output.put_line(s);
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
  PROCEDURE zustand(was VARCHAR2) IS
  BEGIN
    SELECT idx_query_stats_enabled INTO v_en FROM ctx_user_indexes WHERE idx_name = 'CTXS_PRUEF_DB_IX';
    p(RPAD(was, 40) || 'IDX_QUERY_STATS_ENABLED = ' || NVL(v_en, '(leer)'));
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(was, 40) || '-- ' || SQLERRM);
  END;
  PROCEDURE frage(p_q VARCHAR2, p_mal NUMBER) IS
  BEGIN
    FOR k IN 1 .. p_mal LOOP
      EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM ctxs_pruef_db WHERE CONTAINS(text, :1) > 0' INTO n USING p_q;
    END LOOP;
    p('  ' || RPAD(p_q, 22) || LPAD(p_mal, 2) || 'x  ' || LPAD(n, 3) || ' Treffer');
  EXCEPTION WHEN OTHERS THEN
    p('  ' || RPAD(p_q, 22) || '-- ' || SQLERRM);
  END;
  PROCEDURE est(p_typ VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    ctx_report.index_stats(index_name => 'CTXS_PRUEF_DB_IX', report => c, list_size => 10,
                           report_format => 'XML', stat_type => p_typ);
    p(RPAD(p_typ, 24) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms');
    zeige(c, 80);
    IF dbms_lob.istemporary(c) = 1 THEN
      dbms_lob.freetemporary(c);
    END IF;
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(p_typ, 24) || '-- ' || REPLACE(SQLERRM, CHR(10), ' / '));
  END;
BEGIN
  p('=== 1./2. Query-Statistik einschalten');
  zustand('vorher:');
  BEGIN
    ctx_output.enable_query_stats('CTXS_PRUEF_DB_IX');
    p('ENABLE_QUERY_STATS: ok');
  EXCEPTION WHEN OTHERS THEN
    p('ENABLE_QUERY_STATS: ' || REPLACE(SQLERRM, CHR(10), ' / '));
  END;
  zustand('nach ENABLE_QUERY_STATS:');
  BEGIN
    ctx_output.enable_query_stats('CTXS_PRUEF_DB_IX');
    p('ENABLE_QUERY_STATS zum zweiten Mal: ok (kein Fehler)');
  EXCEPTION WHEN OTHERS THEN
    p('ENABLE_QUERY_STATS zum zweiten Mal: ' || REPLACE(SQLERRM, CHR(10), ' / '));
  END;
  p(' ');
  p('=== 3. Abfragen (erwartete Treffer: Faehre 27, Hafen 12, Leuchtturm 8, Sturm 1, Nichtda 0)');
  frage('Faehre', 5);
  frage('Hafen', 3);
  frage('Leuchtturm', 2);
  frage('Sturm', 1);
  frage('Nichtda', 2);
  frage('Haf%', 2);
  frage('Faehre AND Hafen', 2);
  p(' ');
  p('=== 4. Geschaetzte Statistiken (INDEX_STATS stat_type)');
  est('EST_FRAG_STATS');
  est('EST_FREQUENT_TOKENS');
  est('EST_TOKENS_TO_OPTIMIZE');
  est('EST_SLOWEST_QUERIES');
  p(' ');
  p('=== 5. CTXSYS-Tabellen der Query-Statistik');
  FOR t IN (SELECT 'DR$FREQTOKS' tab FROM dual UNION ALL SELECT 'DR$SLOWQRYS' FROM dual) LOOP
    BEGIN
      EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM ctxsys.' || t.tab INTO n;
      p('  ctxsys.' || RPAD(t.tab, 14) || 'lesbar, ' || n || ' Zeilen');
    EXCEPTION WHEN OTHERS THEN
      p('  ctxsys.' || RPAD(t.tab, 14) || '-- ' || SQLERRM);
    END;
  END LOOP;
  n := 0;
  FOR g IN (SELECT grantee, table_name, privilege FROM all_tab_privs
             WHERE table_schema = 'CTXSYS' AND table_name IN ('DR$FREQTOKS', 'DR$SLOWQRYS')
             ORDER BY 2, 3) LOOP
    p('  Recht: ' || g.privilege || ' auf ' || g.table_name || ' fuer ' || g.grantee);
    n := n + 1;
  END LOOP;
  p('  Rechte auf die beiden Tabellen fuer ' || USER || '/PUBLIC: ' || n);
  zustand('am Ende:');
  p('Block 1 fertig.');
END;
/
DECLARE
  q   ctx_report.query_table;
  n   NUMBER;
  v   VARCHAR2(4000);
  PROCEDURE p(s VARCHAR2) IS
  BEGIN
    dbms_output.put_line(s);
  END;
  PROCEDURE frage(p_q VARCHAR2, p_mal NUMBER) IS
  BEGIN
    FOR k IN 1 .. p_mal LOOP
      EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM ctxs_pruef_db WHERE CONTAINS(text, :1) > 0' INTO n USING p_q;
    END LOOP;
    p('  ' || RPAD(p_q, 22) || LPAD(p_mal, 2) || 'x  ' || LPAD(n, 3) || ' Treffer');
  EXCEPTION WHEN OTHERS THEN
    p('  ' || RPAD(p_q, 22) || '-- ' || SQLERRM);
  END;
BEGIN
  p(' ');
  p('=== Query-Log (CTX_OUTPUT.START_QUERY_LOG, QUERY_LOG_SUMMARY)');
  BEGIN
    ctx_output.start_query_log('ctxs_pruef_db');
    p('START_QUERY_LOG: ok');
  EXCEPTION WHEN OTHERS THEN
    p('START_QUERY_LOG: ' || REPLACE(SQLERRM, CHR(10), ' / '));
  END;
  BEGIN
    p('LOGFILENAME: ' || ctx_output.logfilename);
  EXCEPTION WHEN OTHERS THEN
    p('LOGFILENAME: ' || REPLACE(SQLERRM, CHR(10), ' / '));
  END;
  frage('Faehre', 3);
  frage('Nichtda', 1);
  BEGIN
    ctx_output.end_query_log;
    p('END_QUERY_LOG: ok');
  EXCEPTION WHEN OTHERS THEN
    p('END_QUERY_LOG: ' || REPLACE(SQLERRM, CHR(10), ' / '));
  END;
  FOR treffer IN 0 .. 1 LOOP
    BEGIN
      q.DELETE;
      ctx_report.query_log_summary(logfile => 'ctxs_pruef_db', indexname => 'CTXS_PRUEF_DB_IX',
                                   result_table => q, row_num => 10, has_hit => treffer = 1);
      p('QUERY_LOG_SUMMARY ' || CASE WHEN treffer = 1 THEN 'mit' ELSE 'ohne' END || ' Treffer: ' || q.COUNT || ' Zeilen');
      FOR k IN 1 .. q.COUNT LOOP
        p('  ' || LPAD(q(k).times, 4) || 'x  ' || q(k).query);
      END LOOP;
    EXCEPTION WHEN OTHERS THEN
      p('QUERY_LOG_SUMMARY ' || CASE WHEN treffer = 1 THEN 'mit' ELSE 'ohne' END || ' Treffer: '
        || REPLACE(SQLERRM, CHR(10), ' / '));
    END;
  END LOOP;
  BEGIN
    EXECUTE IMMEDIATE 'SELECT value FROM v$diag_info WHERE name = ''Default Trace File''' INTO v;
    p('Trace-Datei der Sitzung (V$DIAG_INFO): ' || v);
  EXCEPTION WHEN OTHERS THEN
    p('V$DIAG_INFO: ' || SQLERRM);
  END;
  p('Pruefung 3 fertig.');
END;
/
