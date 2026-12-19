-- =====================================================================
-- CTX Studio Deluxe - Stufe G0 (Dashboard), Prüfung 1 von 3
-- Testindex mit bekannten Häufigkeiten
-- ---------------------------------------------------------------------
-- Legt an (Präfix CTXS_PRUEF_DB, entfernt mit 04_aufraeumen.sql):
--   CTXS_PRUEF_DB     Dokument i (1..40): "Dokument i: [Faehre] [Hafen]
--                     [Leuchtturm] Kueste Mole"
--                     Faehre bei i <= 20 und i > 30, Hafen bei i mod 3 = 0,
--                     Leuchtturm bei i mod 5 = 0
--   CTXS_PRUEF_DB_IX  CONTEXT, Standard-Lexer; aufgebaut in drei Schüben,
--                     damit Fragmentierung und Garbage entstehen:
--                     1. Dokumente 1-30, Index anlegen
--                     2. Dokumente 31-40, SYNC
--                     3. Dokumente 1-3 löschen, Dokument 4 ändern (+ Sturm), SYNC
-- Erwartet danach (lebend / Einträge in $I einschließlich Garbage):
--   DOKUMENT, KUESTE, MOLE  37 / 41     FAEHRE      27 / 31
--   HAFEN                   12 / 13     LEUCHTTURM   8 / 8
--   STURM                    1 / 1      Garbage-DocIDs: 4 (1, 2, 3, altes 4)
-- Ausführen: in SQL*Plus über 00_alles_sqlplus.sql, oder Cursor in den
-- Block setzen und Strg+Enter in der SQL-Konsole. Gibt es schon
-- Testobjekte, bricht der Block ab: dann zuerst 04_aufraeumen.sql.
-- =====================================================================
DECLARE
  n_alt NUMBER;
  n     NUMBER;
  n2    NUMBER;
  PROCEDURE p(s VARCHAR2) IS
  BEGIN
    dbms_output.put_line(s);
  END;
  FUNCTION txt(i NUMBER) RETURN VARCHAR2 IS
  BEGIN
    RETURN 'Dokument ' || i || ':'
        || CASE WHEN i <= 20 OR i > 30 THEN ' Faehre' END
        || CASE WHEN MOD(i, 3) = 0 THEN ' Hafen' END
        || CASE WHEN MOD(i, 5) = 0 THEN ' Leuchtturm' END
        || ' Kueste Mole';
  END;
  PROCEDURE docs(von NUMBER, bis NUMBER) IS
  BEGIN
    FOR i IN von .. bis LOOP
      EXECUTE IMMEDIATE 'INSERT INTO ctxs_pruef_db (id, text) VALUES (:1, :2)' USING i, txt(i);
    END LOOP;
    COMMIT;
  END;
  PROCEDURE stand(was VARCHAR2) IS
  BEGIN
    EXECUTE IMMEDIATE 'SELECT COUNT(*), COUNT(DISTINCT token_text || ''|'' || token_type) FROM "DR$CTXS_PRUEF_DB_IX$I"' INTO n, n2;
    p(RPAD(was, 44) || '$I-Zeilen ' || LPAD(n, 4) || ', Tokens ' || LPAD(n2, 4));
  END;
BEGIN
  SELECT COUNT(*) INTO n_alt FROM user_objects
   WHERE object_name LIKE 'CTXS\_PRUEF\_DB%' ESCAPE '\' OR object_name LIKE 'DR$CTXS\_PRUEF\_DB%' ESCAPE '\';
  IF n_alt > 0 THEN
    raise_application_error(-20001, 'Es gibt schon ' || n_alt
      || ' Objekte CTXS_PRUEF_DB* - zuerst 04_aufraeumen.sql ausfuehren.');
  END IF;
  EXECUTE IMMEDIATE 'CREATE TABLE ctxs_pruef_db (id NUMBER CONSTRAINT ctxs_pruef_db_pk PRIMARY KEY, text VARCHAR2(400))';
  -- Schub 1: Dokumente 1-30, Index anlegen
  docs(1, 30);
  EXECUTE IMMEDIATE 'CREATE INDEX ctxs_pruef_db_ix ON ctxs_pruef_db (text) INDEXTYPE IS ctxsys.context';
  stand('Schub 1: 30 Dokumente, Index angelegt');
  -- Schub 2: Dokumente 31-40, SYNC
  docs(31, 40);
  ctx_ddl.sync_index('CTXS_PRUEF_DB_IX');
  stand('Schub 2: +10 Dokumente, SYNC');
  -- Schub 3: 1-3 löschen, 4 ändern, SYNC
  EXECUTE IMMEDIATE 'DELETE FROM ctxs_pruef_db WHERE id <= 3';
  EXECUTE IMMEDIATE 'UPDATE ctxs_pruef_db SET text = text || '' Sturm'' WHERE id = 4';
  COMMIT;
  ctx_ddl.sync_index('CTXS_PRUEF_DB_IX');
  stand('Schub 3: -3 Dokumente, 1 geaendert, SYNC');
  EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM ctxs_pruef_db' INTO n;
  p('Dokumente in der Tabelle: ' || n || ' (erwartet 37)');
  SELECT idx_docid_count INTO n FROM ctx_user_indexes WHERE idx_name = 'CTXS_PRUEF_DB_IX';
  p('IDX_DOCID_COUNT: ' || n);
  FOR t IN (SELECT table_name FROM user_tables WHERE table_name LIKE 'DR$CTXS\_PRUEF\_DB\_IX$%' ESCAPE '\' ORDER BY 1) LOOP
    EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM "' || t.table_name || '"' INTO n;
    p('  ' || RPAD(t.table_name, 28) || LPAD(n, 6) || ' Zeilen');
  END LOOP;
  p('Pruefung 1 fertig.');
END;
/
