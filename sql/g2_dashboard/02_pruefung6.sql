-- =====================================================================
-- CTX Studio Deluxe - Stufe G2 (Dashboard), Prüfung 6
-- ---------------------------------------------------------------------
-- Jeder Schritt ist ein eigener Aufruf (ein Zurücksetzen des Paketzustands
-- wirkt erst nach dem Aufruf, der es anstößt). Erwartung laut Prüfung 5:
-- nach einem Fehler von INDEX_STATS scheitert jeder weitere Aufruf in der
-- Sitzung mit leerem ORA-20000.
--   1-3   frische Sitzung: Testindex, CONTEXT2, wieder Testindex
--   4-5   bewusster Fehler (partitioniert ohne Partition), danach Testindex
--   6-9   Zurücksetzen mit MODIFY_PACKAGE_STATE(REINITIALIZE), sonst
--         RESET_PACKAGE, jeweils danach Testindex
--   10-11 Partition mit Namen, danach Testindex
--   12-15 EST_FRAG_STATS in sauberem Zustand, danach Testindex, Zurücksetzen
--   16-17 Typfehler (CTXCAT, DRG-11119), danach Testindex
--   18    TOKEN_INFO und INDEX_SIZE nach einem kaputten INDEX_STATS
--   19    Sektionen je Index aus CTX_USER_INDEX_SECTIONS
-- Nur lesend; die Zurücksetzungen betreffen nur diese Sitzung.
-- =====================================================================
BEGIN
  dbms_output.put_line('Sitzung: SID ' || SYS_CONTEXT('USERENV', 'SID') || ', Benutzer ' || USER);
END;
/
DECLARE
  c CLOB;
  t NUMBER := dbms_utility.get_time;
BEGIN
  ctx_report.index_stats(index_name => 'CTXS_PRUEF_DB_IX', report => c, list_size => 5, report_format => 'XML');
  dbms_output.put_line(RPAD(' 1. INDEX_STATS Testindex, frische Sitzung', 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, '
    || dbms_lob.getlength(c) || ' Zeichen');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD(' 1. INDEX_STATS Testindex, frische Sitzung', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
DECLARE
  c CLOB;
  t NUMBER := dbms_utility.get_time;
BEGIN
  ctx_report.index_stats(index_name => 'NOTIZ_IX', report => c, list_size => 5, report_format => 'XML');
  dbms_output.put_line(RPAD(' 2. INDEX_STATS NOTIZ_IX (CONTEXT2)', 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, '
    || dbms_lob.getlength(c) || ' Zeichen');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD(' 2. INDEX_STATS NOTIZ_IX (CONTEXT2)', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
DECLARE
  c CLOB;
  t NUMBER := dbms_utility.get_time;
BEGIN
  ctx_report.index_stats(index_name => 'CTXS_PRUEF_DB_IX', report => c, list_size => 5, report_format => 'XML');
  dbms_output.put_line(RPAD(' 3. INDEX_STATS Testindex danach', 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, '
    || dbms_lob.getlength(c) || ' Zeichen');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD(' 3. INDEX_STATS Testindex danach', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
DECLARE
  c CLOB;
  t NUMBER := dbms_utility.get_time;
BEGIN
  ctx_report.index_stats(index_name => 'FUNKSPRUCH_IX', report => c, list_size => 5, report_format => 'XML');
  dbms_output.put_line(RPAD(' 4. INDEX_STATS FUNKSPRUCH_IX ohne Partition (Fehler erwartet)', 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, '
    || dbms_lob.getlength(c) || ' Zeichen');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD(' 4. INDEX_STATS FUNKSPRUCH_IX ohne Partition (Fehler erwartet)', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
DECLARE
  c CLOB;
  t NUMBER := dbms_utility.get_time;
BEGIN
  ctx_report.index_stats(index_name => 'CTXS_PRUEF_DB_IX', report => c, list_size => 5, report_format => 'XML');
  dbms_output.put_line(RPAD(' 5. INDEX_STATS Testindex danach', 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, '
    || dbms_lob.getlength(c) || ' Zeichen');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD(' 5. INDEX_STATS Testindex danach', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
BEGIN
  dbms_session.modify_package_state(dbms_session.reinitialize);
  dbms_output.put_line(RPAD(' 6. DBMS_SESSION.MODIFY_PACKAGE_STATE(REINITIALIZE)', 72) || 'ok (wirkt ab dem naechsten Aufruf)');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD(' 6. DBMS_SESSION.MODIFY_PACKAGE_STATE(REINITIALIZE)', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
-- setzt auch DBMS_OUTPUT zurück: Ausgabe wieder einschalten
SET SERVEROUTPUT ON SIZE UNLIMITED
DECLARE
  c CLOB;
  t NUMBER := dbms_utility.get_time;
BEGIN
  ctx_report.index_stats(index_name => 'CTXS_PRUEF_DB_IX', report => c, list_size => 5, report_format => 'XML');
  dbms_output.put_line(RPAD(' 7. INDEX_STATS Testindex danach', 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, '
    || dbms_lob.getlength(c) || ' Zeichen');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD(' 7. INDEX_STATS Testindex danach', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
BEGIN
  dbms_session.reset_package;
  dbms_output.put_line(RPAD(' 8. DBMS_SESSION.RESET_PACKAGE', 72) || 'ok (wirkt ab dem naechsten Aufruf)');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD(' 8. DBMS_SESSION.RESET_PACKAGE', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
-- setzt auch DBMS_OUTPUT zurück: Ausgabe wieder einschalten
SET SERVEROUTPUT ON SIZE UNLIMITED
DECLARE
  c CLOB;
  t NUMBER := dbms_utility.get_time;
BEGIN
  ctx_report.index_stats(index_name => 'CTXS_PRUEF_DB_IX', report => c, list_size => 5, report_format => 'XML');
  dbms_output.put_line(RPAD(' 9. INDEX_STATS Testindex danach', 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, '
    || dbms_lob.getlength(c) || ' Zeichen');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD(' 9. INDEX_STATS Testindex danach', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
DECLARE
  c CLOB;
  t NUMBER := dbms_utility.get_time;
BEGIN
  ctx_report.index_stats(index_name => 'FUNKSPRUCH_IX', report => c, part_name => 'P2024', list_size => 5, report_format => 'XML');
  dbms_output.put_line(RPAD('10. INDEX_STATS FUNKSPRUCH_IX Partition P2024', 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, '
    || dbms_lob.getlength(c) || ' Zeichen');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD('10. INDEX_STATS FUNKSPRUCH_IX Partition P2024', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
DECLARE
  c CLOB;
  t NUMBER := dbms_utility.get_time;
BEGIN
  ctx_report.index_stats(index_name => 'CTXS_PRUEF_DB_IX', report => c, list_size => 5, report_format => 'XML');
  dbms_output.put_line(RPAD('11. INDEX_STATS Testindex danach', 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, '
    || dbms_lob.getlength(c) || ' Zeichen');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD('11. INDEX_STATS Testindex danach', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
DECLARE
  c CLOB;
  t NUMBER := dbms_utility.get_time;
BEGIN
  ctx_report.index_stats(index_name => 'CTXS_PRUEF_DB_IX', report => c, list_size => 5, report_format => 'XML', stat_type => 'EST_FRAG_STATS');
  dbms_output.put_line(RPAD('12. INDEX_STATS Testindex mit stat_type EST_FRAG_STATS', 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, '
    || dbms_lob.getlength(c) || ' Zeichen');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD('12. INDEX_STATS Testindex mit stat_type EST_FRAG_STATS', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
DECLARE
  c CLOB;
  t NUMBER := dbms_utility.get_time;
BEGIN
  ctx_report.index_stats(index_name => 'CTXS_PRUEF_DB_IX', report => c, list_size => 5, report_format => 'XML');
  dbms_output.put_line(RPAD('13. INDEX_STATS Testindex danach', 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, '
    || dbms_lob.getlength(c) || ' Zeichen');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD('13. INDEX_STATS Testindex danach', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
BEGIN
  dbms_session.modify_package_state(dbms_session.reinitialize);
  dbms_output.put_line(RPAD('14. DBMS_SESSION.MODIFY_PACKAGE_STATE(REINITIALIZE)', 72) || 'ok (wirkt ab dem naechsten Aufruf)');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD('14. DBMS_SESSION.MODIFY_PACKAGE_STATE(REINITIALIZE)', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
-- setzt auch DBMS_OUTPUT zurück: Ausgabe wieder einschalten
SET SERVEROUTPUT ON SIZE UNLIMITED
DECLARE
  c CLOB;
  t NUMBER := dbms_utility.get_time;
BEGIN
  ctx_report.index_stats(index_name => 'CTXS_PRUEF_DB_IX', report => c, list_size => 5, report_format => 'XML');
  dbms_output.put_line(RPAD('15. INDEX_STATS Testindex danach', 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, '
    || dbms_lob.getlength(c) || ' Zeichen');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD('15. INDEX_STATS Testindex danach', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
DECLARE
  c CLOB;
  t NUMBER := dbms_utility.get_time;
BEGIN
  ctx_report.index_stats(index_name => 'SEEWETTER_CAT_IX', report => c, list_size => 5, report_format => 'XML');
  dbms_output.put_line(RPAD('16. INDEX_STATS SEEWETTER_CAT_IX (CTXCAT, DRG-11119 erwartet)', 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, '
    || dbms_lob.getlength(c) || ' Zeichen');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD('16. INDEX_STATS SEEWETTER_CAT_IX (CTXCAT, DRG-11119 erwartet)', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
DECLARE
  c CLOB;
  t NUMBER := dbms_utility.get_time;
BEGIN
  ctx_report.index_stats(index_name => 'CTXS_PRUEF_DB_IX', report => c, list_size => 5, report_format => 'XML');
  dbms_output.put_line(RPAD('17. INDEX_STATS Testindex danach', 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, '
    || dbms_lob.getlength(c) || ' Zeichen');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD('17. INDEX_STATS Testindex danach', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
DECLARE
  c CLOB;
  t NUMBER := dbms_utility.get_time;
BEGIN
  ctx_report.index_stats(index_name => 'FUNKSPRUCH_IX', report => c, list_size => 5, report_format => 'XML');
  dbms_output.put_line(RPAD('18a INDEX_STATS FUNKSPRUCH_IX ohne Partition (Fehler erwartet)', 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, '
    || dbms_lob.getlength(c) || ' Zeichen');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD('18a INDEX_STATS FUNKSPRUCH_IX ohne Partition (Fehler erwartet)', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
DECLARE
  c CLOB;
BEGIN
  c := ctx_report.token_info(index_name => 'CTXS_PRUEF_DB_IX', token => 'FAEHRE', token_type => 0, report_format => 'XML');
  dbms_output.put_line(RPAD('18b TOKEN_INFO Testindex danach', 72) || 'ok, ' || dbms_lob.getlength(c) || ' Zeichen');
  c := ctx_report.index_size('CTXS_PRUEF_DB_IX', NULL, 'XML');
  dbms_output.put_line(RPAD('18c INDEX_SIZE Testindex danach', 72) || 'ok, ' || dbms_lob.getlength(c) || ' Zeichen');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD('18b/c TOKEN_INFO/INDEX_SIZE danach', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
BEGIN
  dbms_session.modify_package_state(dbms_session.reinitialize);
  dbms_output.put_line(RPAD('18d DBMS_SESSION.MODIFY_PACKAGE_STATE(REINITIALIZE)', 72) || 'ok (wirkt ab dem naechsten Aufruf)');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD('18d DBMS_SESSION.MODIFY_PACKAGE_STATE(REINITIALIZE)', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
-- setzt auch DBMS_OUTPUT zurück: Ausgabe wieder einschalten
SET SERVEROUTPUT ON SIZE UNLIMITED
DECLARE
  c CLOB;
  t NUMBER := dbms_utility.get_time;
BEGIN
  ctx_report.index_stats(index_name => 'CTXS_PRUEF_DB_IX', report => c, list_size => 5, report_format => 'XML');
  dbms_output.put_line(RPAD('18e INDEX_STATS Testindex danach', 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, '
    || dbms_lob.getlength(c) || ' Zeichen');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line(RPAD('18e INDEX_STATS Testindex danach', 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
END;
/
DECLARE
  s VARCHAR2(4000);
  c CLOB;
BEGIN
  dbms_output.put_line(' ');
  dbms_output.put_line('19. Sektionen je Index');
  FOR k IN (SELECT column_name, data_type FROM all_tab_columns
             WHERE owner = 'CTXSYS' AND table_name = 'CTX_USER_INDEX_SECTIONS' ORDER BY column_id) LOOP
    s := s || k.column_name || ' ' || k.data_type || ', ';
  END LOOP;
  dbms_output.put_line('  Spalten CTX_USER_INDEX_SECTIONS: ' || NVL(RTRIM(s, ', '), '(keine sichtbar)'));
  BEGIN
    c := dbms_xmlgen.getxml('SELECT * FROM ctx_user_index_sections ORDER BY 1, 2, 3');
    IF c IS NULL OR dbms_lob.getlength(c) = 0 THEN
      dbms_output.put_line('  (keine Zeilen)');
    ELSE
      dbms_output.put_line(dbms_lob.substr(c, 30000, 1));
    END IF;
  EXCEPTION WHEN OTHERS THEN
    dbms_output.put_line('  -- ' || REPLACE(SQLERRM, CHR(10), ' / '));
  END;
  dbms_output.put_line(' ');
  dbms_output.put_line('Pruefung 6 fertig.');
END;
/
