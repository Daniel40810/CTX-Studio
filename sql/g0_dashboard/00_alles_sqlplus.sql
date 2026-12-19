-- =====================================================================
-- CTX Studio Deluxe - Stufe G0 (Dashboard): Prüfungen 1-3 in SQL*Plus
-- ---------------------------------------------------------------------
-- Aufruf nach dem Anmelden als CTX_DEMO (z. B. ctx_demo@//localhost:1521/PDBORCL):
--   @C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\sql\g0_dashboard\00_alles_sqlplus.sql
-- Ergebnisse: logs\ctx_g0_pruef1.txt (Testindex), ctx_g0_pruef2.txt
-- (Berichte), ctx_g0_pruef3.txt (Query-Statistik und Query-Log).
-- Läuft nur Sekunden; INDEX_STATS liest allerdings den größten eigenen
-- Index ganz. Aufräumen später mit 04_aufraeumen.sql.
-- =====================================================================
SET DEFINE OFF
SET SERVEROUTPUT ON SIZE UNLIMITED
SET LINESIZE 4200 PAGESIZE 0 TRIMSPOOL ON TRIMOUT ON TAB OFF FEEDBACK ON VERIFY OFF
-- Nur als CTX_DEMO: mit AS SYSDBA wäre die Sitzung SYS und alles landete im Schema SYS
WHENEVER SQLERROR EXIT FAILURE
BEGIN
  IF USER <> 'CTX_DEMO' THEN
    raise_application_error(-20001, 'Angemeldet als ' || USER
      || ' - bitte ohne AS SYSDBA als CTX_DEMO anmelden (sqlplus ctx_demo@pdborcl).');
  END IF;
END;
/
WHENEVER SQLERROR CONTINUE
SPOOL C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\logs\ctx_g0_pruef1.txt
PROMPT === Pruefung G0-1: Testindex mit bekannten Haeufigkeiten
@@01_testindex.sql
SPOOL OFF
SPOOL C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\logs\ctx_g0_pruef2.txt
PROMPT === Pruefung G0-2: Berichte (INDEX_STATS/INDEX_SIZE als XML, $I direkt, Uebersicht)
@@02_berichte.sql
SPOOL OFF
SPOOL C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\logs\ctx_g0_pruef3.txt
PROMPT === Pruefung G0-3: Query-Statistik und Query-Log
@@03_query_stats.sql
SPOOL OFF
PROMPT === Fertig. Ergebnisse in CTX_Studio\logs\ctx_g0_pruef1.txt, ctx_g0_pruef2.txt, ctx_g0_pruef3.txt
