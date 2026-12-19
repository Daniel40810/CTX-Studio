-- =====================================================================
-- CTX Studio Deluxe - Stufe F2b (Sentiment): Prüfungen 1-3 in SQL*Plus
-- ---------------------------------------------------------------------
-- Aufruf nach dem Anmelden als CTX_DEMO (z. B. ctx_demo@//localhost:1521/PDBORCL):
--   @C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\sql\f2b_sentiment\00_alles_sqlplus.sql
-- Nach Prüfung 1 meldet sich das Skript neu an (frische Sitzung für 2 und 3):
-- dann einmal das Passwort eingeben.
-- Ergebnisse: logs\ctx_f2b_pruef0.txt (Anlegen), ctx_f2b_pruef1.txt
-- (Standard-Klassifizierer), ctx_f2b_pruef2.txt (Training/Labels).
-- Aufräumen später mit 04_aufraeumen.sql.
-- =====================================================================
SET DEFINE ON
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
SPOOL C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\logs\ctx_f2b_pruef0.txt
PROMPT === Pruefung 1: Testdaten und Indizes
@@01_testdaten_anlegen.sql
SPOOL OFF
PROMPT === Neu anmelden (frische Sitzung) - bitte das Passwort eingeben:
CONNECT &_USER@&_CONNECT_IDENTIFIER
SET SERVEROUTPUT ON SIZE UNLIMITED
SPOOL C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\logs\ctx_f2b_pruef1.txt
PROMPT === Pruefung 2: Standard-Klassifizierer (1-2 Minuten)
@@02_standard_klassifizierer.sql
SPOOL OFF
SPOOL C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\logs\ctx_f2b_pruef2.txt
PROMPT === Pruefung 3: SA_TRAIN_MODEL und Labels (einige Minuten)
@@03_training_labels.sql
SPOOL OFF
PROMPT === Fertig. Ergebnisse in CTX_Studio\logs\ctx_f2b_pruef0.txt, ctx_f2b_pruef1.txt, ctx_f2b_pruef2.txt
