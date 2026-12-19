-- =====================================================================
-- CTX Studio Deluxe - Stufe F2b (Sentiment): Prüfung 5 in SQL*Plus
-- ---------------------------------------------------------------------
-- Im SQL*Plus-Fenster (angemeldet als CTX_DEMO):
--   @C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\sql\f2b_sentiment\00b_sprachwechsel_sqlplus.sql
-- Meldet sich zuerst neu an (frische Sitzung): einmal das Passwort eingeben.
-- Ergebnis: logs\ctx_f2b_pruef3.txt
-- =====================================================================
SET DEFINE ON
SET LINESIZE 4200 PAGESIZE 0 TRIMSPOOL ON TRIMOUT ON TAB OFF FEEDBACK ON VERIFY OFF
PROMPT === Neu anmelden (frische Sitzung) - bitte das Passwort eingeben:
CONNECT &_USER@&_CONNECT_IDENTIFIER
SET SERVEROUTPUT ON SIZE UNLIMITED
WHENEVER SQLERROR EXIT FAILURE
BEGIN
  IF USER <> 'CTX_DEMO' THEN
    raise_application_error(-20001, 'Angemeldet als ' || USER
      || ' - bitte ohne AS SYSDBA als CTX_DEMO anmelden (sqlplus ctx_demo@pdborcl).');
  END IF;
END;
/
WHENEVER SQLERROR CONTINUE
SPOOL C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\logs\ctx_f2b_pruef3.txt
PROMPT === Pruefung 5: Sprachwechsel je Aufruf (unter einer Minute)
@@05_sprachwechsel.sql
SPOOL OFF
PROMPT === Fertig. Ergebnis in CTX_Studio\logs\ctx_f2b_pruef3.txt
