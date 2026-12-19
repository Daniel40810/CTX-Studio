-- =====================================================================
-- CTX Studio Deluxe - Stufe F2b (Sentiment): Prüfung 6 in SQL*Plus
-- Was legt beim Standard-Klassifizierer die Sprache fest - und was hebt
-- es wieder auf?
-- ---------------------------------------------------------------------
-- Im SQL*Plus-Fenster (angemeldet als CTX_DEMO):
--   @C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\sql\f2b_sentiment\00c_sprache_festgelegt_sqlplus.sql
-- Meldet sich zuerst neu an (frische Sitzung): einmal das Passwort eingeben.
-- Jeder Test: Lauf vorher, Aktion, Lauf nachher. Zwischen den Tests wird
-- die Sitzung mit DBMS_SESSION zurückgesetzt - ob das wirkt, zeigt jeweils
-- die nächste Zeile "vorher" (beide Sprachen = zurückgesetzt).
-- Ergebnis: logs\ctx_f2b_pruef4.txt
-- =====================================================================
SET DEFINE ON
SET LINESIZE 4200 PAGESIZE 0 TRIMSPOOL ON TRIMOUT ON TAB OFF FEEDBACK OFF VERIFY OFF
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
SPOOL C:\Users\Dan40810\Documents\NetBeansProjects\CTX_Studio\logs\ctx_f2b_pruef4.txt
PROMPT === Pruefung 6 laeuft (unter einer Minute)
@@06_schritt.sql beginn "Start"
@@06_schritt.sql test_thema_de "T1 Thema unter GERMAN"
EXEC dbms_session.reset_package
@@06_schritt.sql notiz "nach DBMS_SESSION.RESET_PACKAGE"
@@06_schritt.sql test_thema_en "T2 Thema unter AMERICAN"
EXEC dbms_session.modify_package_state(dbms_session.reinitialize)
@@06_schritt.sql notiz "nach DBMS_SESSION.MODIFY_PACKAGE_STATE(REINITIALIZE)"
@@06_schritt.sql test_pol_lang "T3 POLICY_LANGUAGES"
EXEC dbms_session.reset_package
@@06_schritt.sql notiz "nach DBMS_SESSION.RESET_PACKAGE"
@@06_schritt.sql test_pol_pos "T4 POLICY_PART_OF_SPEECH/NOUN_PHRASES"
EXEC dbms_session.reset_package
@@06_schritt.sql notiz "nach DBMS_SESSION.RESET_PACKAGE"
@@06_schritt.sql test_pol_stem "T5 POLICY_STEMS (GERMAN)"
EXEC dbms_session.reset_package
@@06_schritt.sql notiz "nach DBMS_SESSION.RESET_PACKAGE"
@@06_schritt.sql test_trainiert "T6 trainierter Klassifizierer"
EXEC dbms_session.reset_package
@@06_schritt.sql notiz "nach DBMS_SESSION.RESET_PACKAGE"
@@06_schritt.sql test_contains "T7 CONTAINS"
EXEC dbms_session.reset_package
@@06_schritt.sql notiz "nach DBMS_SESSION.RESET_PACKAGE"
@@06_schritt.sql test_snippet "T8 CTX_DOC.SNIPPET"
@@06_schritt.sql ende "Ende"
SELECT n, txt FROM ctxs_pruef_out WHERE n BETWEEN 6000 AND 6999 ORDER BY n;
SPOOL OFF
PROMPT === Fertig. Ergebnis in CTX_Studio\logs\ctx_f2b_pruef4.txt
