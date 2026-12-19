-- =====================================================================
-- CTX Studio Deluxe - Stufe F2b (Sentiment), Prüfung 4 von 4
-- Aufräumen
-- ---------------------------------------------------------------------
-- Entfernt alles aus den Prüfungen 1-3:
--   1. die trainierten Klassifizierer (SA_DROP_MODEL)
--   2. Objekte, die SA_TRAIN_MODEL angelegt und SA_DROP_MODEL nicht wieder
--      entfernt hat (laut CTXS_PRUEF_SA_OBJ: Mining-Modelle, Tabellen ...),
--      dazu die Reste im Papierkorb (SA_DROP_MODEL löscht ohne PURGE)
--   3. Indizes, Views, Tabellen, Policies und Preferences CTXS_PRUEF_SA*
--   4. CTXS_PRUEF_OUT - deshalb VORHER die Ergebnisse als CSV exportieren!
-- Seit dem F2b2-Test in der App auch: CTXS_PRUEF_SA_SENT (_2), die
-- Label-Tabelle CTXS_PRUEF_SA_SA_LBL und Reste eines abgebrochenen
-- Ersetzens (CTXS_TEST_SA_NEU, View CTXS_TEST_SA_TRAIN_V).
-- Läuft auch nach einem Abbruch und mehrfach; was fehlt, wird übersprungen.
-- Ausgabe im Reiter DBMS_OUTPUT.
-- =====================================================================

DECLARE
  TYPE t_namen IS TABLE OF VARCHAR2(30);
  modelle t_namen := t_namen(
            'CTXS_PRUEF_SA_DOKU', 'CTXS_PRUEF_SA_K12', 'CTXS_PRUEF_SA_K21', 'CTXS_PRUEF_SA_K10',
            'CTXS_PRUEF_SA_KPM', 'CTXS_PRUEF_SA_K123', 'CTXS_PRUEF_SA_KTXT', 'CTXS_PRUEF_SA_K1',
            'CTXS_PRUEF_SA_AUTO', 'CTXS_PRUEF_SA_MITPREF', 'CTXS_PRUEF_SA_KOMMA',
            'CTXS_PRUEF_SA_ZULANG_1234', 'CTXS_PRUEF_SA_WEG',
            'CTXS_PRUEF_SA_SENT', 'CTXS_PRUEF_SA_SENT_2', 'CTXS_TEST_SA_NEU');
  tabellen t_namen := t_namen(
            'CTXS_PRUEF_SA_KAT', 'CTXS_PRUEF_SA_SA_LBL', 'CTXS_PRUEF_SA_SEG', 'CTXS_PRUEF_SA_SEG5', 'CTXS_PRUEF_SA_V', 'CTXS_PRUEF_SA_W', 'CTXS_PRUEF_SA_OBJ',
            'CTXS_PRUEF_SA', 'CTXS_PRUEF_OUT');
  c     SYS_REFCURSOR;
  v_typ VARCHAR2(30);
  v_nam VARCHAR2(128);
  v_org VARCHAR2(128);
  n     NUMBER;
  drm   t_namen := t_namen();   -- Mining-Modelle DRM$<object_id> der Klassifizierer aus 1.
  PROCEDURE x(p_was VARCHAR2, p_stmt VARCHAR2) IS
  BEGIN
    EXECUTE IMMEDIATE p_stmt;
    dbms_output.put_line('ok  ' || p_was);
  EXCEPTION WHEN OTHERS THEN
    dbms_output.put_line('--  ' || p_was || ': ' || SUBSTR(REPLACE(SQLERRM, CHR(10), ' '), 1, 160));
  END;
  FUNCTION da(p_typ VARCHAR2, p_name VARCHAR2) RETURN BOOLEAN IS
    z NUMBER;
  BEGIN
    IF p_typ = 'CTX-PREFERENCE' THEN
      SELECT COUNT(*) INTO z FROM ctx_user_preferences WHERE pre_name = p_name;
    ELSIF p_typ = 'CTX-INDEX' THEN
      SELECT COUNT(*) INTO z FROM ctx_user_indexes WHERE idx_name = p_name;
    ELSE
      SELECT COUNT(*) INTO z FROM user_objects WHERE object_type = p_typ AND object_name = p_name;
    END IF;
    RETURN z > 0;
  END;
BEGIN
  -- 1. trainierte Klassifizierer -------------------------------------------
  FOR i IN 1 .. modelle.COUNT LOOP
    BEGIN
      SELECT 'DRM$' || object_id INTO v_nam FROM user_objects
       WHERE object_type = 'TABLE' AND object_name = modelle(i);
      drm.EXTEND;
      drm(drm.COUNT) := v_nam;
    EXCEPTION WHEN NO_DATA_FOUND THEN
      NULL;
    END;
    BEGIN
      EXECUTE IMMEDIATE 'BEGIN ctx_cls.sa_drop_model(:1); END;' USING modelle(i);
      dbms_output.put_line('ok  SA_DROP_MODEL ' || modelle(i));
    EXCEPTION WHEN OTHERS THEN
      NULL;   -- gab es nicht (mehr)
    END;
  END LOOP;
  -- 2. Reste aus dem Training laut CTXS_PRUEF_SA_OBJ --------------------------
  BEGIN
    OPEN c FOR q'~SELECT objekt_typ, objekt_name FROM ctxs_pruef_sa_obj
                   WHERE objekt_typ IN ('CTX-INDEX', 'MINING MODEL', 'TABLE', 'VIEW', 'CTX-PREFERENCE')
                   GROUP BY objekt_typ, objekt_name
                   ORDER BY CASE objekt_typ WHEN 'CTX-INDEX' THEN 1 WHEN 'MINING MODEL' THEN 2
                                            WHEN 'VIEW' THEN 3 WHEN 'TABLE' THEN 4 ELSE 5 END, objekt_name~';
    LOOP
      FETCH c INTO v_typ, v_nam;
      EXIT WHEN c%NOTFOUND;
      IF da(v_typ, v_nam) THEN
        IF v_typ = 'CTX-INDEX' THEN
          x('Index ' || v_nam, 'DROP INDEX "' || v_nam || '" FORCE');
          IF da(v_typ, v_nam) THEN
            x('Policy ' || v_nam, 'BEGIN ctx_ddl.drop_policy(''' || v_nam || '''); END;');
          END IF;
        ELSIF v_typ = 'MINING MODEL' THEN
          x('Mining-Modell ' || v_nam, 'BEGIN dbms_data_mining.drop_model(''' || v_nam || ''', TRUE); END;');
        ELSIF v_typ = 'VIEW' THEN
          x('View ' || v_nam, 'DROP VIEW "' || v_nam || '"');
        ELSIF v_typ = 'TABLE' THEN
          x('Tabelle ' || v_nam, 'DROP TABLE "' || v_nam || '" PURGE');
        ELSE
          x('Preference ' || v_nam, 'BEGIN ctx_ddl.drop_preference(''' || v_nam || '''); END;');
        END IF;
      END IF;
    END LOOP;
    CLOSE c;
  EXCEPTION WHEN OTHERS THEN
    IF c%ISOPEN THEN CLOSE c; END IF;
    dbms_output.put_line('--  CTXS_PRUEF_SA_OBJ: ' || SUBSTR(REPLACE(SQLERRM, CHR(10), ' '), 1, 160));
  END;
  -- 2b. Papierkorb: SA_DROP_MODEL löscht ohne PURGE, Reste gezielt entfernen --
  BEGIN
    OPEN c FOR q'~SELECT r.object_name, r.original_name FROM user_recyclebin r
                   WHERE r.type = 'TABLE'
                     AND (r.original_name LIKE 'CTXS\_PRUEF\_SA%' ESCAPE '\'
                          OR r.original_name LIKE 'DR$DR$CTXS\_PRUEF\_SA%' ESCAPE '\'
                          OR r.original_name LIKE 'CTXS\_TEST\_SA%' ESCAPE '\'
                          OR r.original_name LIKE 'DR$DR$CTXS\_TEST\_SA%' ESCAPE '\'
                          OR EXISTS (SELECT 1 FROM ctxs_pruef_sa_obj o
                                      WHERE o.objekt_typ = 'MINING MODEL'
                                        AND r.original_name LIKE 'DM$__' || o.objekt_name))~';
    LOOP
      FETCH c INTO v_nam, v_org;
      EXIT WHEN c%NOTFOUND;
      x('Papierkorb ' || v_org, 'PURGE TABLE "' || v_nam || '"');
    END LOOP;
    CLOSE c;
  EXCEPTION WHEN OTHERS THEN
    IF c%ISOPEN THEN CLOSE c; END IF;
    dbms_output.put_line('--  Papierkorb: ' || SUBSTR(REPLACE(SQLERRM, CHR(10), ' '), 1, 160));
  END;
  -- Modelltabellen der in 1. gelöschten Klassifizierer (DM$__DRM$<id>)
  FOR k IN 1 .. drm.COUNT LOOP
    FOR r IN (SELECT object_name, original_name FROM user_recyclebin
               WHERE type = 'TABLE' AND original_name LIKE 'DM$__' || drm(k)) LOOP
      x('Papierkorb ' || r.original_name, 'PURGE TABLE "' || r.object_name || '"');
    END LOOP;
  END LOOP;
  -- 3. feste Testobjekte -----------------------------------------------------
  FOR i IN (SELECT idx_name FROM ctx_user_indexes WHERE idx_name LIKE 'CTXS\_PRUEF\_SA%' ESCAPE '\'
              AND idx_name IN (SELECT index_name FROM user_indexes)) LOOP
    x('Index ' || i.idx_name, 'DROP INDEX ' || i.idx_name || ' FORCE');
  END LOOP;
  FOR i IN (SELECT idx_name FROM ctx_user_indexes WHERE idx_name LIKE 'CTXS\_PRUEF\_SA%' ESCAPE '\') LOOP
    x('Policy ' || i.idx_name, 'BEGIN ctx_ddl.drop_policy(''' || i.idx_name || '''); END;');
  END LOOP;
  FOR v IN (SELECT view_name FROM user_views
             WHERE view_name LIKE 'CTXS\_PRUEF\_SA%' ESCAPE '\' OR view_name = 'CTXS_TEST_SA_TRAIN_V') LOOP
    x('View ' || v.view_name, 'DROP VIEW ' || v.view_name);
  END LOOP;
  FOR i IN 1 .. tabellen.COUNT LOOP
    IF da('TABLE', tabellen(i)) THEN
      x('Tabelle ' || tabellen(i), 'DROP TABLE ' || tabellen(i) || ' CASCADE CONSTRAINTS PURGE');
    END IF;
  END LOOP;
  FOR r IN (SELECT pre_name FROM ctx_user_preferences WHERE pre_name LIKE 'CTXS\_PRUEF\_SA%' ESCAPE '\') LOOP
    x('Preference ' || r.pre_name, 'BEGIN ctx_ddl.drop_preference(''' || r.pre_name || '''); END;');
  END LOOP;
  -- 4. Kontrolle -------------------------------------------------------------
  SELECT COUNT(*) INTO n FROM user_objects
   WHERE object_name LIKE 'CTXS\_PRUEF%' ESCAPE '\' OR object_name LIKE 'DR$CTXS\_PRUEF%' ESCAPE '\';
  dbms_output.put_line('Rest: ' || n || ' Objekte CTXS_PRUEF* / DR$CTXS_PRUEF*');
  SELECT COUNT(*) INTO n FROM user_objects
   WHERE object_name LIKE 'CTXS\_TEST\_SA%' ESCAPE '\' OR object_name LIKE 'DR$CTXS\_TEST\_SA%' ESCAPE '\';
  dbms_output.put_line('Rest: ' || n || ' Objekte CTXS_TEST_SA* (Ersetzen/Training)');
  SELECT COUNT(*) INTO n FROM ctx_user_preferences WHERE pre_name LIKE 'CTXS\_PRUEF%' ESCAPE '\';
  dbms_output.put_line('Rest: ' || n || ' Preferences CTXS_PRUEF*');
END;
/
