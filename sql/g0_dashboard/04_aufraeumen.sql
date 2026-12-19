-- =====================================================================
-- CTX Studio Deluxe - Stufe G0 (Dashboard): Aufräumen
-- ---------------------------------------------------------------------
-- Schaltet die Query-Statistik des Testindex aus (Oracle löscht dabei
-- ihre Einträge), entfernt CTXS_PRUEF_DB_IX und CTXS_PRUEF_DB, aus Prüfung 4
-- CTXS_PRUEF_DB_RX, CTXS_PRUEF_DB_REGEL und CTXS_PRUEF_DB_MERK, samt Resten
-- im Papierkorb. Läuft auch mehrfach; was fehlt, wird übersprungen.
-- Rechte aus 05_rechte_als_dba.sql bleiben - Rücknahme steht dort.
-- =====================================================================
DECLARE
  n NUMBER;
  PROCEDURE p(s VARCHAR2) IS
  BEGIN
    dbms_output.put_line(s);
  END;
  PROCEDURE x(p_was VARCHAR2, p_stmt VARCHAR2) IS
  BEGIN
    EXECUTE IMMEDIATE p_stmt;
    p('ok  ' || p_was);
  EXCEPTION WHEN OTHERS THEN
    p('--  ' || p_was || ': ' || SUBSTR(REPLACE(SQLERRM, CHR(10), ' '), 1, 160));
  END;
BEGIN
  BEGIN
    ctx_output.end_query_log;
  EXCEPTION WHEN OTHERS THEN
    NULL;
  END;
  x('DISABLE_QUERY_STATS', 'BEGIN ctx_output.disable_query_stats(''CTXS_PRUEF_DB_IX''); END;');
  x('Index CTXS_PRUEF_DB_IX', 'DROP INDEX ctxs_pruef_db_ix FORCE');
  x('Tabelle CTXS_PRUEF_DB', 'DROP TABLE ctxs_pruef_db CASCADE CONSTRAINTS PURGE');
  x('Index CTXS_PRUEF_DB_RX', 'DROP INDEX ctxs_pruef_db_rx FORCE');
  x('Tabelle CTXS_PRUEF_DB_REGEL', 'DROP TABLE ctxs_pruef_db_regel CASCADE CONSTRAINTS PURGE');
  x('Tabelle CTXS_PRUEF_DB_MERK', 'DROP TABLE ctxs_pruef_db_merk PURGE');
  FOR r IN (SELECT object_name, original_name FROM user_recyclebin
             WHERE type = 'TABLE'
               AND (original_name LIKE 'CTXS\_PRUEF\_DB%' ESCAPE '\'
                    OR original_name LIKE 'DR$CTXS\_PRUEF\_DB%' ESCAPE '\')) LOOP
    x('Papierkorb ' || r.original_name, 'PURGE TABLE "' || r.object_name || '"');
  END LOOP;
  SELECT COUNT(*) INTO n FROM user_objects
   WHERE object_name LIKE 'CTXS\_PRUEF\_DB%' ESCAPE '\' OR object_name LIKE 'DR$CTXS\_PRUEF\_DB%' ESCAPE '\';
  p('Rest: ' || n || ' Objekte CTXS_PRUEF_DB* / DR$CTXS_PRUEF_DB*');
  SELECT COUNT(*) INTO n FROM user_recyclebin
   WHERE original_name LIKE 'CTXS\_PRUEF\_DB%' ESCAPE '\' OR original_name LIKE 'DR$CTXS\_PRUEF\_DB%' ESCAPE '\';
  p('Rest im Papierkorb: ' || n);
END;
/
