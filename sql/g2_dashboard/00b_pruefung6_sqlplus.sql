-- =====================================================================
-- CTX Studio Deluxe - Stufe G2 (Dashboard): Prüfung 6 in SQL*Plus
-- Ist INDEX_STATS nach einem Fehler für den Rest der Sitzung kaputt?
-- ---------------------------------------------------------------------
-- Aufruf nach dem Anmelden als CTX_DEMO:
--   @C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\sql\g2_dashboard\00b_pruefung6_sqlplus.sql
-- Das Skript meldet sich ZUERST neu an (frische Sitzung, keine Reste aus
-- Prüfung 5): einmal das Passwort eingeben.
-- Nur lesend. Ergebnis: logs\ctx_g2_pruef6.txt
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
SPOOL C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\logs\ctx_g2_pruef6.txt
PROMPT === Pruefung G2-6: INDEX_STATS nach einem Fehler, Zuruecksetzen, Sektionen je Index
@@02_pruefung6.sql
SPOOL OFF
PROMPT === Fertig. Ergebnis in CTX_Studio\logs\ctx_g2_pruef6.txt
