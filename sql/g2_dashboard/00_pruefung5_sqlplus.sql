-- =====================================================================
-- CTX Studio Deluxe - Stufe G2 (Dashboard, Index im Detail): Prüfung 5
-- ---------------------------------------------------------------------
-- Aufruf nach dem Anmelden als CTX_DEMO (z. B. ctx_demo@//localhost:1521/PDBORCL):
--   @C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\sql\g2_dashboard\00_pruefung5_sqlplus.sql
-- Nur lesend. Voraussetzung: Testindex CTXS_PRUEF_DB_IX aus G0 (Prüfung 1).
-- Ergebnis: logs\ctx_g2_pruef5.txt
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
SPOOL C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\logs\ctx_g2_pruef5.txt
PROMPT === Pruefung G2-5: TOKEN_INFO, $K/$N, Token-Typen, Partitionen, Kosten
@@01_pruefung5.sql
SPOOL OFF
PROMPT === Fertig. Ergebnis in CTX_Studio\logs\ctx_g2_pruef5.txt
