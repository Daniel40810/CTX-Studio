-- =====================================================================
-- CTX Studio Deluxe - Stufe G0 (Dashboard), Prüfung 4, Sitzung B
-- ---------------------------------------------------------------------
--   6. Query-Log über Sitzungsgrenzen: sieht eine neue Sitzung die
--      Abfragen, die Sitzung A geloggt hat - ohne eigenes Loggen, mit dem
--      Namen oder Pfad der Trace-Datei von A, nach eigenem Loggen?
-- Voraussetzung: 06_pruefung4_a.sql in einer anderen Sitzung.
-- =====================================================================
DECLARE
  q  ctx_report.query_table;
  n  NUMBER;
  v  VARCHAR2(4000);
  va VARCHAR2(4000);
  PROCEDURE p(s VARCHAR2) IS
  BEGIN
    dbms_output.put_line(s);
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
  PROCEDURE summary(was VARCHAR2, p_hit BOOLEAN, p_log VARCHAR2) IS
  BEGIN
    q.DELETE;
    ctx_report.query_log_summary(logfile => p_log, indexname => 'CTXS_PRUEF_DB_IX', result_table => q,
                                 row_num => 10, has_hit => p_hit);
    p(RPAD(was, 52) || q.COUNT || ' Zeilen');
    FOR k IN 1 .. q.COUNT LOOP
      p('      ' || LPAD(q(k).times, 4) || 'x  ' || q(k).query);
    END LOOP;
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(was, 52) || REPLACE(SQLERRM, CHR(10), ' / '));
  END;
BEGIN
  p(' ');
  p('=== 6. Query-Log in einer neuen Sitzung B');
  BEGIN
    EXECUTE IMMEDIATE 'SELECT value FROM v$diag_info WHERE name = ''Default Trace File''' INTO v;
  EXCEPTION WHEN OTHERS THEN
    v := '(' || SQLERRM || ')';
  END;
  BEGIN
    EXECUTE IMMEDIATE 'SELECT v FROM ctxs_pruef_db_merk WHERE k = ''TRACE_A''' INTO va;
  EXCEPTION WHEN OTHERS THEN
    va := NULL;
  END;
  p('Sitzung B: SID ' || SYS_CONTEXT('USERENV', 'SID') || ', Trace ' || v);
  p('Sitzung A hatte: ' || NVL(va, '(nicht gemerkt)'));
  summary('B ohne eigenes Loggen, mit Treffern', TRUE, 'ctxs_pruef_a');
  summary('B ohne eigenes Loggen, ohne Treffer', FALSE, 'ctxs_pruef_a');
  IF va IS NOT NULL AND va NOT LIKE '(%' THEN
    summary('B mit vollem Pfad der Trace-Datei von A', TRUE, va);
    summary('B mit Dateiname der Trace-Datei von A', TRUE, REGEXP_SUBSTR(va, '[^\/]+$'));
  END IF;
  ctx_output.start_query_log('ctxs_pruef_b');
  frage('Hafen', 2);
  ctx_output.end_query_log;
  summary('B nach eigenem Loggen (erwartet nur Hafen 2)', TRUE, 'ctxs_pruef_b');
  p(' ');
  p('Pruefung 4 fertig.');
END;
/
