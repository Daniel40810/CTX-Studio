-- =====================================================================
-- CTX Studio Deluxe - Stufe G2 (Dashboard, Index im Detail), Prüfung 5
-- ---------------------------------------------------------------------
--   1. TOKEN_INFO als XML und Text auf dem Testindex: FAEHRE (31 Einträge,
--      davon 4 gelöscht) und 4 (altes und neues Dokument 4) - Aufbau,
--      DocIDs, Positionen, sind gelöschte erkennbar?
--      Dazu $K (DocID -> ROWID) und $N (gelöschte DocIDs) und die ROWIDs
--      der Tabelle zum Vergleich.
--   2. TOKEN_INFO auf CONTEXT2, CTXCAT, CTXRULE (je häufigstes Token)
--   3. Token-Typen: welche kommen in allen $I vor (mit Beispiel), Sektionen
--      der Section Groups (CTX_USER_SECTIONS) gegen CTX_REPORT.TOKEN_TYPE
--   4. Partitionierter Index (FUNKSPRUCH_IX): CTX_USER_INDEX_PARTITIONS,
--      INDEX_STATS und TOKEN_INFO mit und ohne part_name
--   5. Kosten auf dem größten Index: Top-Tokens nach Dokumenten, Zeilen,
--      Größe (DBMS_LOB.GETLENGTH(token_info)), je Typ, INDEX_STATS mit
--      list_size 100
-- Nur lesend; legt nichts an.
-- =====================================================================
DECLARE
  v_ix   VARCHAR2(128);
  v_max  NUMBER := -1;
  v_part VARCHAR2(128);
  v_grp  VARCHAR2(128);
  v_sec  VARCHAR2(4000);
  v_tok  VARCHAR2(4000);
  v_typ  NUMBER;
  v_a    VARCHAR2(4000);
  v_n1   NUMBER;
  v_n2   NUMBER;
  v_n3   NUMBER;
  v_t    NUMBER;
  v_c    CLOB;
  v_cur  SYS_REFCURSOR;
  PROCEDURE p(s VARCHAR2) IS
  BEGIN
    dbms_output.put_line(s);
  END;
  PROCEDURE titel(s VARCHAR2) IS
  BEGIN
    p(' ');
    p('=== ' || s);
  END;
  FUNCTION ms(t0 NUMBER) RETURN NUMBER IS
  BEGIN
    RETURN (dbms_utility.get_time - t0) * 10;
  END;
  FUNCTION err RETURN VARCHAR2 IS
  BEGIN
    RETURN REPLACE(SUBSTR(SQLERRM, 1, 300), CHR(10), ' / ');
  END;
  PROCEDURE zeige(c CLOB, p_max NUMBER) IS
    pos NUMBER := 1;
    nl  NUMBER;
    len NUMBER := NVL(dbms_lob.getlength(c), 0);
    z   NUMBER := 0;
    s   VARCHAR2(32767);
  BEGIN
    WHILE pos <= len AND z < p_max LOOP
      nl := dbms_lob.instr(c, CHR(10), pos);
      IF nl = 0 OR nl - pos > 2000 THEN
        s := dbms_lob.substr(c, LEAST(2000, len - pos + 1), pos);
        pos := pos + LENGTH(s);
      ELSE
        s := dbms_lob.substr(c, nl - pos, pos);
        pos := nl + 1;
      END IF;
      p('  | ' || RTRIM(s, CHR(13)));
      z := z + 1;
    END LOOP;
    IF pos <= len THEN
      p('  | ... (' || (len - pos + 1) || ' Zeichen mehr)');
    END IF;
  END;
  PROCEDURE tags(c CLOB) IS
  BEGIN
    FOR x IN (SELECT t.nm, COUNT(*) anz
                FROM XMLTABLE('//*' PASSING XMLTYPE(c) COLUMNS nm VARCHAR2(200) PATH 'local-name(.)') t
               GROUP BY t.nm ORDER BY 1) LOOP
      p('    Element ' || RPAD(x.nm, 34) || x.anz);
    END LOOP;
  EXCEPTION WHEN OTHERS THEN
    p('    -- XML nicht lesbar: ' || err);
  END;
  PROCEDURE tinfo(p_ix VARCHAR2, p_tok VARCHAR2, p_typ NUMBER, p_part VARCHAR2, p_fmt VARCHAR2, p_zeilen NUMBER) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.token_info(index_name => p_ix, token => p_tok, token_type => p_typ, part_name => p_part,
                               raw_info => 'N', decoded_info => 'Y', report_format => p_fmt);
    p('TOKEN_INFO ' || p_ix || ' "' || p_tok || '" Typ ' || p_typ || CASE WHEN p_part IS NOT NULL THEN ' Partition ' || p_part END
      || ', ' || p_fmt || ': ' || ms(t) || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
    IF p_fmt = 'XML' THEN
      tags(c);
    END IF;
    IF p_zeilen > 0 THEN
      zeige(c, p_zeilen);
    END IF;
  EXCEPTION WHEN OTHERS THEN
    p('TOKEN_INFO ' || p_ix || ' "' || p_tok || '" Typ ' || p_typ || CASE WHEN p_part IS NOT NULL THEN ' Partition ' || p_part END
      || ': ' || err);
  END;
  PROCEDURE stats_kurz(p_ix VARCHAR2, p_part VARCHAR2, p_list NUMBER) IS
    c  CLOB;
    t0 NUMBER := dbms_utility.get_time;
    s  VARCHAR2(4000);
  BEGIN
    ctx_report.index_stats(index_name => p_ix, report => c, part_name => p_part, list_size => p_list, report_format => 'XML');
    FOR y IN (SELECT z.nm, z.val
                FROM XMLTABLE('//STAT_STATISTIC' PASSING XMLTYPE(c)
                       COLUMNS nm VARCHAR2(200) PATH '@NAME', val VARCHAR2(200) PATH '.') z
               WHERE z.nm IN ('indexed documents', 'allocated docids', '$I rows', 'unique tokens',
                              'estimated $I rows if optimal', 'estimated row fragmentation', 'garbage docids')) LOOP
      s := s || y.nm || ' = ' || y.val || '; ';
    END LOOP;
    p('INDEX_STATS ' || p_ix || CASE WHEN p_part IS NOT NULL THEN ' Partition ' || p_part END || ', list_size ' || p_list
      || ': ' || ms(t0) || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen: ' || s);
  EXCEPTION WHEN OTHERS THEN
    p('INDEX_STATS ' || p_ix || CASE WHEN p_part IS NOT NULL THEN ' Partition ' || p_part END || ': ' || err);
  END;
  PROCEDURE xmlgen(p_sql VARCHAR2, p_zeilen NUMBER) IS
    c CLOB;
  BEGIN
    c := dbms_xmlgen.getxml(p_sql);
    IF c IS NULL OR dbms_lob.getlength(c) = 0 THEN
      p('  (keine Zeilen)');
    ELSE
      zeige(c, p_zeilen);
    END IF;
  EXCEPTION WHEN OTHERS THEN
    p('  -- ' || err);
  END;
  PROCEDURE spalten(p_owner VARCHAR2, p_tab VARCHAR2) IS
    s VARCHAR2(4000);
  BEGIN
    FOR c IN (SELECT column_name, data_type FROM all_tab_columns WHERE owner = p_owner AND table_name = p_tab ORDER BY column_id) LOOP
      s := s || c.column_name || ' ' || c.data_type || ', ';
    END LOOP;
    p('  Spalten ' || p_tab || ': ' || NVL(RTRIM(s, ', '), '(keine sichtbar)'));
  END;
  PROCEDURE topliste(p_was VARCHAR2, p_sql VARCHAR2) IS
    t NUMBER := dbms_utility.get_time;
    k NUMBER := 0;
    s VARCHAR2(4000);
  BEGIN
    OPEN v_cur FOR p_sql;
    LOOP
      FETCH v_cur INTO v_a, v_n1;
      EXIT WHEN v_cur%NOTFOUND;
      k := k + 1;
      IF k <= 8 THEN
        s := s || v_a || ' ' || v_n1 || '; ';
      END IF;
    END LOOP;
    CLOSE v_cur;
    p(RPAD(p_was, 40) || LPAD(ms(t), 6) || ' ms, ' || k || ' Zeilen: ' || s);
  EXCEPTION WHEN OTHERS THEN
    IF v_cur%ISOPEN THEN
      CLOSE v_cur;
    END IF;
    p(RPAD(p_was, 40) || err);
  END;
BEGIN
  -- 1. TOKEN_INFO auf dem Testindex ---------------------------------------------
  titel('1. TOKEN_INFO auf CTXS_PRUEF_DB_IX, dazu $K und $N');
  tinfo('CTXS_PRUEF_DB_IX', 'FAEHRE', 0, NULL, 'XML', 150);
  tinfo('CTXS_PRUEF_DB_IX', 'FAEHRE', 0, NULL, 'TEXT', 120);
  tinfo('CTXS_PRUEF_DB_IX', '4', 0, NULL, 'XML', 60);
  tinfo('CTXS_PRUEF_DB_IX', 'faehre', 0, NULL, 'XML', 0);
  tinfo('CTXS_PRUEF_DB_IX', 'GIBTSNICHT', 0, NULL, 'XML', 20);
  spalten(USER, 'DR$CTXS_PRUEF_DB_IX$K');
  spalten(USER, 'DR$CTXS_PRUEF_DB_IX$N');
  p('  $K:');
  xmlgen('SELECT * FROM "DR$CTXS_PRUEF_DB_IX$K" WHERE ROWNUM <= 8', 60);
  p('  $N:');
  xmlgen('SELECT * FROM "DR$CTXS_PRUEF_DB_IX$N"', 40);
  p('  Tabelle (ROWID und ID der ersten Dokumente):');
  xmlgen('SELECT ROWIDTOCHAR(ROWID) rid, id FROM ctxs_pruef_db WHERE id <= 6 ORDER BY id', 40);
  -- 2. TOKEN_INFO auf anderen Typen ------------------------------------------
  titel('2. TOKEN_INFO auf CONTEXT2, CTXCAT, CTXRULE');
  FOR i IN (SELECT idx_name, idx_type FROM ctx_user_indexes
             WHERE idx_type <> 'CONTEXT' AND idx_name NOT LIKE 'DR$%$RS' AND idx_name NOT LIKE 'CTXS\_PRUEF\_DB%' ESCAPE '\'
             ORDER BY idx_type, idx_name) LOOP
    spalten(USER, 'DR$' || i.idx_name || '$I');
    v_tok := NULL;
    BEGIN
      EXECUTE IMMEDIATE 'SELECT token_text, token_type FROM (SELECT token_text, token_type, SUM(token_count) n FROM "DR$'
        || i.idx_name || '$I" GROUP BY token_text, token_type ORDER BY 3 DESC) WHERE ROWNUM = 1' INTO v_tok, v_typ;
    EXCEPTION WHEN OTHERS THEN
      p('  ' || i.idx_name || ' (' || i.idx_type || '): kein Token aus $I: ' || err);
    END;
    IF v_tok IS NOT NULL THEN
      tinfo(i.idx_name, v_tok, v_typ, NULL, 'XML', 25);
    ELSE
      tinfo(i.idx_name, 'SEEWETTER', 0, NULL, 'XML', 10);
    END IF;
  END LOOP;
  -- 3. Token-Typen und Sektionen ---------------------------------------------
  titel('3. Token-Typen in allen $I (mit Beispiel) und Sektionen');
  FOR t IN (SELECT t.table_name FROM user_tables t
             WHERE t.table_name LIKE 'DR$%$I'
               AND EXISTS (SELECT 1 FROM user_tab_columns c WHERE c.table_name = t.table_name AND c.column_name = 'TOKEN_TYPE')
             ORDER BY 1) LOOP
    BEGIN
      OPEN v_cur FOR 'SELECT token_type, COUNT(DISTINCT token_text), COUNT(*), MIN(token_text) FROM "' || t.table_name
                  || '" GROUP BY token_type ORDER BY 1';
      LOOP
        FETCH v_cur INTO v_n1, v_n2, v_n3, v_a;
        EXIT WHEN v_cur%NOTFOUND;
        p('  ' || RPAD(t.table_name, 34) || ' Typ ' || LPAD(v_n1, 4) || ': ' || LPAD(v_n2, 6) || ' Tokens, '
          || LPAD(v_n3, 6) || ' Zeilen, z. B. ' || SUBSTR(v_a, 1, 40));
      END LOOP;
      CLOSE v_cur;
    EXCEPTION WHEN OTHERS THEN
      IF v_cur%ISOPEN THEN
        CLOSE v_cur;
      END IF;
      p('  ' || t.table_name || ': ' || err);
    END;
  END LOOP;
  spalten('CTXSYS', 'CTX_USER_SECTIONS');
  FOR g IN (SELECT DISTINCT o.ixo_index_name ix, o.ixo_object grp FROM ctx_user_index_objects o
             WHERE o.ixo_class = 'SECTION_GROUP' AND o.ixo_index_name NOT LIKE 'DR$%$RS' ORDER BY 1) LOOP
    v_grp := REPLACE(SUBSTR(g.grp, INSTR(g.grp, '.') + 1), '"', '');
    p('  ' || g.ix || ': Section Group ' || g.grp);
    -- alle Spalten der Sektionen (Spaltennamen siehe oben), dann der Typ je Sektion laut TOKEN_TYPE
    xmlgen('SELECT * FROM ctx_user_sections WHERE sec_section_group = ''' || REPLACE(v_grp, '''', '''''') || '''', 60);
    BEGIN
      OPEN v_cur FOR 'SELECT sec_type, sec_name FROM ctx_user_sections WHERE sec_section_group = :1 ORDER BY 2' USING v_grp;
      LOOP
        FETCH v_cur INTO v_a, v_tok;
        EXIT WHEN v_cur%NOTFOUND;
        v_n1 := NULL;
        v_sec := NULL;
        BEGIN
          v_n1 := ctx_report.token_type(g.ix, CASE WHEN v_a LIKE '%FIELD%' THEN 'FIELD ' || v_tok || ' TEXT'
                                                    WHEN v_a LIKE '%ZONE%' THEN 'ZONE SEC'
                                                    WHEN v_a LIKE '%ATTR%' THEN 'ATTR SEC'
                                                    ELSE 'TEXT' END);
        EXCEPTION WHEN OTHERS THEN
          v_sec := err;
        END;
        p('    ' || RPAD(NVL(v_a, '?'), 16) || RPAD(NVL(v_tok, '?'), 24) || ' TOKEN_TYPE ' || NVL(TO_CHAR(v_n1), '(' || v_sec || ')'));
      END LOOP;
      CLOSE v_cur;
    EXCEPTION WHEN OTHERS THEN
      IF v_cur%ISOPEN THEN
        CLOSE v_cur;
      END IF;
      p('    Sektionen lesen: ' || err);
    END;
  END LOOP;
  -- 4. Partitionierter Index -------------------------------------------------
  titel('4. Partitionierter Index');
  spalten('CTXSYS', 'CTX_USER_INDEX_PARTITIONS');
  xmlgen('SELECT * FROM ctx_user_index_partitions ORDER BY 1, 2', 80);
  FOR t IN (SELECT table_name FROM user_tables WHERE table_name LIKE 'DR$%#%$I' ORDER BY 1) LOOP
    p('  Partitionstabelle ' || t.table_name);
  END LOOP;
  v_part := NULL;
  BEGIN
    EXECUTE IMMEDIATE 'SELECT ixp_index_name, ixp_index_partition_name FROM ctx_user_index_partitions '
      || 'ORDER BY ixp_index_name, ixp_id FETCH FIRST 1 ROWS ONLY' INTO v_ix, v_part;
  EXCEPTION WHEN OTHERS THEN
    p('  Partition lesen: ' || err);
  END;
  IF v_part IS NOT NULL THEN
    p('  Index ' || v_ix || ', erste Partition ' || v_part);
    stats_kurz(v_ix, NULL, 20);
    stats_kurz(v_ix, v_part, 20);
    v_tok := NULL;
    FOR t IN (SELECT table_name FROM user_tables WHERE table_name LIKE 'DR$' || v_ix || '#%$I' ORDER BY 1) LOOP
      IF v_tok IS NULL THEN
        BEGIN
          EXECUTE IMMEDIATE 'SELECT token_text, token_type FROM (SELECT token_text, token_type, SUM(token_count) n FROM "'
            || t.table_name || '" WHERE token_type = 0 GROUP BY token_text, token_type ORDER BY 3 DESC) WHERE ROWNUM = 1'
            INTO v_tok, v_typ;
          p('  Token aus ' || t.table_name || ': ' || v_tok);
        EXCEPTION WHEN OTHERS THEN
          NULL;
        END;
      END IF;
    END LOOP;
    IF v_tok IS NOT NULL THEN
      tinfo(v_ix, v_tok, v_typ, NULL, 'XML', 0);
      tinfo(v_ix, v_tok, v_typ, v_part, 'XML', 15);
    END IF;
  END IF;
  -- 5. Kosten auf dem größten Index ------------------------------------------
  titel('5. Kosten auf dem groessten eigenen CONTEXT-Index');
  v_ix := NULL;
  FOR i IN (SELECT idx_name FROM ctx_user_indexes
             WHERE idx_type = 'CONTEXT' AND idx_name NOT LIKE 'DR$%$RS' AND idx_name NOT LIKE 'CTXS\_%' ESCAPE '\') LOOP
    BEGIN
      EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM "DR$' || i.idx_name || '$I"' INTO v_n1;
      IF v_n1 > v_max THEN
        v_max := v_n1;
        v_ix := i.idx_name;
      END IF;
    EXCEPTION WHEN OTHERS THEN
      NULL;
    END;
  END LOOP;
  p('  ' || NVL(v_ix, '(keiner)') || ' mit ' || v_max || ' $I-Zeilen');
  IF v_ix IS NOT NULL THEN
    topliste('Top 20 TEXT nach Dokumenten',
      'SELECT token_text, SUM(token_count) FROM "DR$' || v_ix || '$I" WHERE token_type = 0 GROUP BY token_text ORDER BY 2 DESC FETCH FIRST 20 ROWS ONLY');
    topliste('Top 20 TEXT nach $I-Zeilen',
      'SELECT token_text, COUNT(*) FROM "DR$' || v_ix || '$I" WHERE token_type = 0 GROUP BY token_text ORDER BY 2 DESC FETCH FIRST 20 ROWS ONLY');
    topliste('Top 20 TEXT nach Groesse (Bytes)',
      'SELECT token_text, SUM(dbms_lob.getlength(token_info)) FROM "DR$' || v_ix || '$I" WHERE token_type = 0 GROUP BY token_text ORDER BY 2 DESC FETCH FIRST 20 ROWS ONLY');
    topliste('Top 20 alle Typen nach Dokumenten',
      'SELECT token_text || '' ('' || token_type || '')'', SUM(token_count) FROM "DR$' || v_ix || '$I" GROUP BY token_text, token_type ORDER BY 2 DESC FETCH FIRST 20 ROWS ONLY');
    topliste('Je Typ: Tokens',
      'SELECT TO_CHAR(token_type), COUNT(DISTINCT token_text) FROM "DR$' || v_ix || '$I" GROUP BY token_type ORDER BY 1');
    topliste('Suche LIKE ''LEU%'' nach Dokumenten',
      'SELECT token_text, SUM(token_count) FROM "DR$' || v_ix || '$I" WHERE token_type = 0 AND token_text LIKE ''LEU%'' GROUP BY token_text ORDER BY 2 DESC FETCH FIRST 20 ROWS ONLY');
    stats_kurz(v_ix, NULL, 20);
    stats_kurz(v_ix, NULL, 100);
    BEGIN
      EXECUTE IMMEDIATE 'SELECT token_text, token_type FROM (SELECT token_text, token_type, SUM(token_count) n FROM "DR$'
        || v_ix || '$I" WHERE token_type = 0 GROUP BY token_text, token_type ORDER BY 3 DESC) WHERE ROWNUM = 1' INTO v_tok, v_typ;
      tinfo(v_ix, v_tok, v_typ, NULL, 'XML', 0);
    EXCEPTION WHEN OTHERS THEN
      p('  ' || err);
    END;
  END IF;
  p(' ');
  p('Pruefung 5 fertig.');
END;
/
