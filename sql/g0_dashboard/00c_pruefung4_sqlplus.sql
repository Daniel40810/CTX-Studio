-- =====================================================================
-- CTX Studio Deluxe - Stufe G0 (Dashboard): Prüfung 4 in SQL*Plus
-- ---------------------------------------------------------------------
-- Aufruf nach dem Anmelden als CTX_DEMO (z. B. ctx_demo@//localhost:1521/PDBORCL):
--   @C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\sql\g0_dashboard\00c_pruefung4_sqlplus.sql
-- Nach Sitzung A meldet sich das Skript neu an (Sitzung B, für den
-- Query-Log über Sitzungsgrenzen): dann einmal das Passwort eingeben.
-- Voraussetzung: Testobjekte aus Prüfung 1 (CTXS_PRUEF_DB_IX).
-- Ergebnis: logs\ctx_g0_pruef4.txt (beide Sitzungen)
-- =====================================================================
SET DEFINE ON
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
SPOOL C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\logs\ctx_g0_pruef4.txt
PROMPT === Pruefung G0-4, Sitzung A
@@06_pruefung4_a.sql
SPOOL OFF
PROMPT === Neu anmelden (Sitzung B) - bitte das Passwort eingeben:
CONNECT &_USER@&_CONNECT_IDENTIFIER
SET SERVEROUTPUT ON SIZE UNLIMITED
SPOOL C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\logs\ctx_g0_pruef4.txt APPEND
PROMPT === Pruefung G0-4, Sitzung B
@@07_pruefung4_b.sql
SPOOL OFF
PROMPT === Fertig. Ergebnis in CTX_Studio\logs\ctx_g0_pruef4.txt
