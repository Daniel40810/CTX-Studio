-- =====================================================================
-- CTX Studio Deluxe - Stufe G0/G3 (Dashboard): Rechte für die geschätzten
-- Statistiken - NUR AUF AUSDRÜCKLICHEN WUNSCH, ALS DBA
-- ---------------------------------------------------------------------
-- CTX_REPORT.INDEX_STATS mit stat_type EST_* (häufig abgefragte Tokens,
-- langsamste Abfragen, lohnendes Optimieren, geschätzte Fragmentierung)
-- verlangt laut Oracle-Doku 21c diese Rechte für den aufrufenden Benutzer.
-- Ohne sie bleibt die Query-Statistik im Dashboard auf Ein/Aus beschränkt.
--
-- Ausführen als SYS (AS SYSDBA) in der PDB PDBORCL, z. B.
--   sqlplus / as sysdba
--   ALTER SESSION SET CONTAINER = PDBORCL;
--   @...\sql\g0_dashboard\05_rechte_als_dba.sql
-- Danach als CTX_DEMO Prüfung 3 wiederholen: 00b_query_stats_sqlplus.sql
--
-- Rücknahme:
--   REVOKE SELECT, INSERT, DELETE, UPDATE ON ctxsys.dr$slowqrys FROM ctx_demo;
--   REVOKE SELECT, INSERT, DELETE, UPDATE ON ctxsys.dr$freqtoks FROM ctx_demo;
-- =====================================================================
SET DEFINE OFF
SET SERVEROUTPUT ON
WHENEVER SQLERROR EXIT FAILURE
BEGIN
  IF SYS_CONTEXT('USERENV', 'CON_NAME') <> 'PDBORCL' THEN
    raise_application_error(-20001, 'Container ist ' || SYS_CONTEXT('USERENV', 'CON_NAME')
      || ' - zuerst ALTER SESSION SET CONTAINER = PDBORCL;');
  END IF;
END;
/
WHENEVER SQLERROR CONTINUE
SELECT owner, object_name, object_type FROM dba_objects
 WHERE owner = 'CTXSYS' AND object_name IN ('DR$SLOWQRYS', 'DR$FREQTOKS');
GRANT SELECT, INSERT, DELETE, UPDATE ON ctxsys.dr$slowqrys TO ctx_demo;
GRANT SELECT, INSERT, DELETE, UPDATE ON ctxsys.dr$freqtoks TO ctx_demo;
