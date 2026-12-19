-- =====================================================================
-- CTX Studio Deluxe - Stufe G0: Prüfung 3 wiederholen (z. B. nach
-- 05_rechte_als_dba.sql), als CTX_DEMO in SQL*Plus:
--   @C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\sql\g0_dashboard\00b_query_stats_sqlplus.sql
-- Ergebnis: logs\ctx_g0_pruef3b.txt
-- =====================================================================
SET DEFINE OFF
SET SERVEROUTPUT ON SIZE UNLIMITED
SET LINESIZE 4200 PAGESIZE 0 TRIMSPOOL ON TRIMOUT ON TAB OFF FEEDBACK ON VERIFY OFF
WHENEVER SQLERROR EXIT FAILURE
BEGIN
  IF USER <> 'CTX_DEMO' THEN
    raise_application_error(-20001, 'Angemeldet als ' || USER
      || ' - bitte ohne AS SYSDBA als CTX_DEMO anmelden (sqlplus ctx_demo@pdborcl).');
  END IF;
END;
/
WHENEVER SQLERROR CONTINUE
SPOOL C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\logs\ctx_g0_pruef3b.txt
PROMPT === Pruefung G0-3 (Wiederholung): Query-Statistik und Query-Log
@@03_query_stats.sql
SPOOL OFF
PROMPT === Fertig. Ergebnis in CTX_Studio\logs\ctx_g0_pruef3b.txt
