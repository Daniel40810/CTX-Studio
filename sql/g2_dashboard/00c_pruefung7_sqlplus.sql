-- =====================================================================
-- CTX Studio Deluxe - Stufe G2 (Dashboard): Prüfung 7 in SQL*Plus
-- Scheitert INDEX_STATS nur im SELBEN Aufruf nach einem Fehler?
-- ---------------------------------------------------------------------
-- Aufruf nach dem Anmelden als CTX_DEMO:
--   @C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\sql\g2_dashboard\00c_pruefung7_sqlplus.sql
-- Das Skript meldet sich ZUERST neu an (frische Sitzung, keine Reste aus
-- Prüfung 6): einmal das Passwort eingeben.
-- Nur lesend. Ergebnis: logs\ctx_g2_pruef7.txt
-- =====================================================================
SET DEFINE ON
PROMPT === Neu anmelden (frische Sitzung) - bitte das Passwort eingeben:
CONNECT &_USER@&_CONNECT_IDENTIFIER
SET DEFINE OFF
SET SERVEROUTPUT ON SIZE UNLIMITED
SET LINESIZE 4200 PAGESIZE 0 TRIMSPOOL ON TRIMOUT ON TAB OFF FEEDBACK OFF VERIFY OFF
WHENEVER SQLERROR EXIT FAILURE
BEGIN
  IF USER <> 'CTX_DEMO' THEN
    raise_application_error(-20001, 'Angemeldet als ' || USER
      || ' - bitte ohne AS SYSDBA als CTX_DEMO anmelden (sqlplus ctx_demo@pdborcl).');
  END IF;
END;
/
WHENEVER SQLERROR CONTINUE
SPOOL C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\logs\ctx_g2_pruef7.txt
PROMPT === Pruefung G2-7: CTX_REPORT nach einem Fehler im selben und im naechsten Aufruf
@@03_pruefung7.sql
SPOOL OFF
PROMPT === Fertig. Ergebnis in CTX_Studio\logs\ctx_g2_pruef7.txt
