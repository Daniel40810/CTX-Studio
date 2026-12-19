-- =====================================================================
-- CTX Studio Deluxe - Stufe G2 (Dashboard), Prüfung 7
-- ---------------------------------------------------------------------
-- Prüfung 5 lief als EIN PL/SQL-Block (ein Aufruf), Prüfung 6 als viele
-- einzelne Aufrufe. Verdacht: nach einem Fehler von CTX_REPORT scheitert
-- INDEX_STATS im SELBEN Aufruf mit leerem ORA-20000, im nächsten Aufruf
-- ist alles wieder gut. Jeder Buchstabe unten ist ein eigener Aufruf
-- (ein PL/SQL-Block), die Ziffern laufen darin nacheinander.
--   A    nur Erfolge in einem Aufruf (Grundlinie)
--   B-C  INDEX_STATS-Fehler (DRG-13102), danach im selben / im nächsten Aufruf
--   D-E  TOKEN_INFO-Fehler auf SDATA-Marker (DRG-12700)
--   F-G  TOKEN_INFO-Fehler auf CTXCAT (DRG-11119)
--   H-I  INDEX_STATS-Fehler auf CTXCAT (DRG-11119)
--   J    ORT_DOSSIER_IX mit part_name => NULL, list_size 20 und 100
--   K    EST_FRAG_STATS mit normalem INDEX_STATS gemischt
--   L-M  Fehler, danach EST_FRAG_STATS (wie in G0?)
-- Bei Fehlern ohne DRG-Nummer wird zusätzlich der Backtrace ausgegeben.
-- Nur lesend, legt nichts an.
-- =====================================================================
BEGIN
  dbms_output.put_line('Sitzung: SID ' || SYS_CONTEXT('USERENV', 'SID') || ', Benutzer ' || USER);
END;
/
-- Aufruf A: ein Aufruf, nur Erfolge (geht ein zweites INDEX_STATS im selben Aufruf?)
DECLARE
  PROCEDURE p(s VARCHAR2) IS
  BEGIN
    dbms_output.put_line(s);
  END;
  FUNCTION fehler RETURN VARCHAR2 IS
    s VARCHAR2(32767) := REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / ');
  BEGIN
    IF INSTR(s, 'DRG-') = 0 THEN
      s := s || ' || Backtrace: ' || REPLACE(RTRIM(dbms_utility.format_error_backtrace, CHR(10)), CHR(10), ' / ');
    END IF;
    RETURN SUBSTR(s, 1, 1500);
  END;
  PROCEDURE st(l VARCHAR2, ix VARCHAR2, pt VARCHAR2, est VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    IF pt IS NULL AND est IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML');
    ELSIF pt IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML', stat_type => est);
    ELSE
      ctx_report.index_stats(index_name => ix, report => c, part_name => pt, list_size => 5, report_format => 'XML');
    END IF;
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE ti(l VARCHAR2, ix VARCHAR2, tok VARCHAR2, typ NUMBER) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.token_info(index_name => ix, token => tok, token_type => typ, report_format => 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE sz(l VARCHAR2, ix VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.index_size(ix, NULL, 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
BEGIN
  p(' ');
  p('Aufruf A: ein Aufruf, nur Erfolge (geht ein zweites INDEX_STATS im selben Aufruf?)');
  st('A1 INDEX_STATS Testindex', 'CTXS_PRUEF_DB_IX', NULL, NULL);
  st('A2 INDEX_STATS Testindex nochmal', 'CTXS_PRUEF_DB_IX', NULL, NULL);
  st('A3 INDEX_STATS NOTIZ_IX (CONTEXT2)', 'NOTIZ_IX', NULL, NULL);
  ti('A4 TOKEN_INFO Testindex FAEHRE', 'CTXS_PRUEF_DB_IX', 'FAEHRE', 0);
  sz('A5 INDEX_SIZE Testindex', 'CTXS_PRUEF_DB_IX');
  st('A6 INDEX_STATS Testindex', 'CTXS_PRUEF_DB_IX', NULL, NULL);
END;
/
-- Aufruf B: ein Aufruf: Fehler von INDEX_STATS (DRG-13102), danach alles im selben Aufruf
DECLARE
  PROCEDURE p(s VARCHAR2) IS
  BEGIN
    dbms_output.put_line(s);
  END;
  FUNCTION fehler RETURN VARCHAR2 IS
    s VARCHAR2(32767) := REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / ');
  BEGIN
    IF INSTR(s, 'DRG-') = 0 THEN
      s := s || ' || Backtrace: ' || REPLACE(RTRIM(dbms_utility.format_error_backtrace, CHR(10)), CHR(10), ' / ');
    END IF;
    RETURN SUBSTR(s, 1, 1500);
  END;
  PROCEDURE st(l VARCHAR2, ix VARCHAR2, pt VARCHAR2, est VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    IF pt IS NULL AND est IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML');
    ELSIF pt IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML', stat_type => est);
    ELSE
      ctx_report.index_stats(index_name => ix, report => c, part_name => pt, list_size => 5, report_format => 'XML');
    END IF;
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE ti(l VARCHAR2, ix VARCHAR2, tok VARCHAR2, typ NUMBER) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.token_info(index_name => ix, token => tok, token_type => typ, report_format => 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE sz(l VARCHAR2, ix VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.index_size(ix, NULL, 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
BEGIN
  p(' ');
  p('Aufruf B: ein Aufruf: Fehler von INDEX_STATS (DRG-13102), danach alles im selben Aufruf');
  st('B1 INDEX_STATS FUNKSPRUCH_IX ohne Partition (Fehler erwartet)', 'FUNKSPRUCH_IX', NULL, NULL);
  st('B2 INDEX_STATS Testindex', 'CTXS_PRUEF_DB_IX', NULL, NULL);
  st('B3 INDEX_STATS FUNKSPRUCH_IX Partition P2024', 'FUNKSPRUCH_IX', 'P2024', NULL);
  ti('B4 TOKEN_INFO Testindex FAEHRE', 'CTXS_PRUEF_DB_IX', 'FAEHRE', 0);
  sz('B5 INDEX_SIZE Testindex', 'CTXS_PRUEF_DB_IX');
  st('B6 INDEX_STATS Testindex', 'CTXS_PRUEF_DB_IX', NULL, NULL);
END;
/
-- Aufruf C: neuer Aufruf
DECLARE
  PROCEDURE p(s VARCHAR2) IS
  BEGIN
    dbms_output.put_line(s);
  END;
  FUNCTION fehler RETURN VARCHAR2 IS
    s VARCHAR2(32767) := REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / ');
  BEGIN
    IF INSTR(s, 'DRG-') = 0 THEN
      s := s || ' || Backtrace: ' || REPLACE(RTRIM(dbms_utility.format_error_backtrace, CHR(10)), CHR(10), ' / ');
    END IF;
    RETURN SUBSTR(s, 1, 1500);
  END;
  PROCEDURE st(l VARCHAR2, ix VARCHAR2, pt VARCHAR2, est VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    IF pt IS NULL AND est IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML');
    ELSIF pt IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML', stat_type => est);
    ELSE
      ctx_report.index_stats(index_name => ix, report => c, part_name => pt, list_size => 5, report_format => 'XML');
    END IF;
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE ti(l VARCHAR2, ix VARCHAR2, tok VARCHAR2, typ NUMBER) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.token_info(index_name => ix, token => tok, token_type => typ, report_format => 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE sz(l VARCHAR2, ix VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.index_size(ix, NULL, 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
BEGIN
  p(' ');
  p('Aufruf C: neuer Aufruf');
  st('C1 INDEX_STATS Testindex', 'CTXS_PRUEF_DB_IX', NULL, NULL);
END;
/
-- Aufruf D: ein Aufruf: Fehler von TOKEN_INFO auf SDATA-Marker (DRG-12700)
DECLARE
  PROCEDURE p(s VARCHAR2) IS
  BEGIN
    dbms_output.put_line(s);
  END;
  FUNCTION fehler RETURN VARCHAR2 IS
    s VARCHAR2(32767) := REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / ');
  BEGIN
    IF INSTR(s, 'DRG-') = 0 THEN
      s := s || ' || Backtrace: ' || REPLACE(RTRIM(dbms_utility.format_error_backtrace, CHR(10)), CHR(10), ' / ');
    END IF;
    RETURN SUBSTR(s, 1, 1500);
  END;
  PROCEDURE st(l VARCHAR2, ix VARCHAR2, pt VARCHAR2, est VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    IF pt IS NULL AND est IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML');
    ELSIF pt IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML', stat_type => est);
    ELSE
      ctx_report.index_stats(index_name => ix, report => c, part_name => pt, list_size => 5, report_format => 'XML');
    END IF;
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE ti(l VARCHAR2, ix VARCHAR2, tok VARCHAR2, typ NUMBER) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.token_info(index_name => ix, token => tok, token_type => typ, report_format => 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE sz(l VARCHAR2, ix VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.index_size(ix, NULL, 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
BEGIN
  p(' ');
  p('Aufruf D: ein Aufruf: Fehler von TOKEN_INFO auf SDATA-Marker (DRG-12700)');
  ti('D1 TOKEN_INFO SCHIFF_JSON_IX DR$NOTNULL Typ 101 (Fehler erwartet)', 'SCHIFF_JSON_IX', 'DR$NOTNULL', 101);
  st('D2 INDEX_STATS Testindex', 'CTXS_PRUEF_DB_IX', NULL, NULL);
  ti('D3 TOKEN_INFO Testindex FAEHRE', 'CTXS_PRUEF_DB_IX', 'FAEHRE', 0);
END;
/
-- Aufruf E: neuer Aufruf
DECLARE
  PROCEDURE p(s VARCHAR2) IS
  BEGIN
    dbms_output.put_line(s);
  END;
  FUNCTION fehler RETURN VARCHAR2 IS
    s VARCHAR2(32767) := REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / ');
  BEGIN
    IF INSTR(s, 'DRG-') = 0 THEN
      s := s || ' || Backtrace: ' || REPLACE(RTRIM(dbms_utility.format_error_backtrace, CHR(10)), CHR(10), ' / ');
    END IF;
    RETURN SUBSTR(s, 1, 1500);
  END;
  PROCEDURE st(l VARCHAR2, ix VARCHAR2, pt VARCHAR2, est VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    IF pt IS NULL AND est IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML');
    ELSIF pt IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML', stat_type => est);
    ELSE
      ctx_report.index_stats(index_name => ix, report => c, part_name => pt, list_size => 5, report_format => 'XML');
    END IF;
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE ti(l VARCHAR2, ix VARCHAR2, tok VARCHAR2, typ NUMBER) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.token_info(index_name => ix, token => tok, token_type => typ, report_format => 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE sz(l VARCHAR2, ix VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.index_size(ix, NULL, 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
BEGIN
  p(' ');
  p('Aufruf E: neuer Aufruf');
  st('E1 INDEX_STATS Testindex', 'CTXS_PRUEF_DB_IX', NULL, NULL);
END;
/
-- Aufruf F: ein Aufruf: Fehler von TOKEN_INFO auf CTXCAT (DRG-11119)
DECLARE
  PROCEDURE p(s VARCHAR2) IS
  BEGIN
    dbms_output.put_line(s);
  END;
  FUNCTION fehler RETURN VARCHAR2 IS
    s VARCHAR2(32767) := REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / ');
  BEGIN
    IF INSTR(s, 'DRG-') = 0 THEN
      s := s || ' || Backtrace: ' || REPLACE(RTRIM(dbms_utility.format_error_backtrace, CHR(10)), CHR(10), ' / ');
    END IF;
    RETURN SUBSTR(s, 1, 1500);
  END;
  PROCEDURE st(l VARCHAR2, ix VARCHAR2, pt VARCHAR2, est VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    IF pt IS NULL AND est IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML');
    ELSIF pt IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML', stat_type => est);
    ELSE
      ctx_report.index_stats(index_name => ix, report => c, part_name => pt, list_size => 5, report_format => 'XML');
    END IF;
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE ti(l VARCHAR2, ix VARCHAR2, tok VARCHAR2, typ NUMBER) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.token_info(index_name => ix, token => tok, token_type => typ, report_format => 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE sz(l VARCHAR2, ix VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.index_size(ix, NULL, 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
BEGIN
  p(' ');
  p('Aufruf F: ein Aufruf: Fehler von TOKEN_INFO auf CTXCAT (DRG-11119)');
  ti('F1 TOKEN_INFO SEEWETTER_CAT_IX (Fehler erwartet)', 'SEEWETTER_CAT_IX', 'SEEWETTER', 0);
  st('F2 INDEX_STATS Testindex', 'CTXS_PRUEF_DB_IX', NULL, NULL);
END;
/
-- Aufruf G: neuer Aufruf
DECLARE
  PROCEDURE p(s VARCHAR2) IS
  BEGIN
    dbms_output.put_line(s);
  END;
  FUNCTION fehler RETURN VARCHAR2 IS
    s VARCHAR2(32767) := REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / ');
  BEGIN
    IF INSTR(s, 'DRG-') = 0 THEN
      s := s || ' || Backtrace: ' || REPLACE(RTRIM(dbms_utility.format_error_backtrace, CHR(10)), CHR(10), ' / ');
    END IF;
    RETURN SUBSTR(s, 1, 1500);
  END;
  PROCEDURE st(l VARCHAR2, ix VARCHAR2, pt VARCHAR2, est VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    IF pt IS NULL AND est IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML');
    ELSIF pt IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML', stat_type => est);
    ELSE
      ctx_report.index_stats(index_name => ix, report => c, part_name => pt, list_size => 5, report_format => 'XML');
    END IF;
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE ti(l VARCHAR2, ix VARCHAR2, tok VARCHAR2, typ NUMBER) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.token_info(index_name => ix, token => tok, token_type => typ, report_format => 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE sz(l VARCHAR2, ix VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.index_size(ix, NULL, 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
BEGIN
  p(' ');
  p('Aufruf G: neuer Aufruf');
  st('G1 INDEX_STATS Testindex', 'CTXS_PRUEF_DB_IX', NULL, NULL);
END;
/
-- Aufruf H: ein Aufruf: Fehler von INDEX_STATS auf CTXCAT (DRG-11119)
DECLARE
  PROCEDURE p(s VARCHAR2) IS
  BEGIN
    dbms_output.put_line(s);
  END;
  FUNCTION fehler RETURN VARCHAR2 IS
    s VARCHAR2(32767) := REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / ');
  BEGIN
    IF INSTR(s, 'DRG-') = 0 THEN
      s := s || ' || Backtrace: ' || REPLACE(RTRIM(dbms_utility.format_error_backtrace, CHR(10)), CHR(10), ' / ');
    END IF;
    RETURN SUBSTR(s, 1, 1500);
  END;
  PROCEDURE st(l VARCHAR2, ix VARCHAR2, pt VARCHAR2, est VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    IF pt IS NULL AND est IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML');
    ELSIF pt IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML', stat_type => est);
    ELSE
      ctx_report.index_stats(index_name => ix, report => c, part_name => pt, list_size => 5, report_format => 'XML');
    END IF;
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE ti(l VARCHAR2, ix VARCHAR2, tok VARCHAR2, typ NUMBER) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.token_info(index_name => ix, token => tok, token_type => typ, report_format => 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE sz(l VARCHAR2, ix VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.index_size(ix, NULL, 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
BEGIN
  p(' ');
  p('Aufruf H: ein Aufruf: Fehler von INDEX_STATS auf CTXCAT (DRG-11119)');
  st('H1 INDEX_STATS SEEWETTER_CAT_IX (Fehler erwartet)', 'SEEWETTER_CAT_IX', NULL, NULL);
  st('H2 INDEX_STATS Testindex', 'CTXS_PRUEF_DB_IX', NULL, NULL);
  ti('H3 TOKEN_INFO Testindex FAEHRE', 'CTXS_PRUEF_DB_IX', 'FAEHRE', 0);
END;
/
-- Aufruf I: neuer Aufruf
DECLARE
  PROCEDURE p(s VARCHAR2) IS
  BEGIN
    dbms_output.put_line(s);
  END;
  FUNCTION fehler RETURN VARCHAR2 IS
    s VARCHAR2(32767) := REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / ');
  BEGIN
    IF INSTR(s, 'DRG-') = 0 THEN
      s := s || ' || Backtrace: ' || REPLACE(RTRIM(dbms_utility.format_error_backtrace, CHR(10)), CHR(10), ' / ');
    END IF;
    RETURN SUBSTR(s, 1, 1500);
  END;
  PROCEDURE st(l VARCHAR2, ix VARCHAR2, pt VARCHAR2, est VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    IF pt IS NULL AND est IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML');
    ELSIF pt IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML', stat_type => est);
    ELSE
      ctx_report.index_stats(index_name => ix, report => c, part_name => pt, list_size => 5, report_format => 'XML');
    END IF;
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE ti(l VARCHAR2, ix VARCHAR2, tok VARCHAR2, typ NUMBER) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.token_info(index_name => ix, token => tok, token_type => typ, report_format => 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE sz(l VARCHAR2, ix VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.index_size(ix, NULL, 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
BEGIN
  p(' ');
  p('Aufruf I: neuer Aufruf');
  st('I1 INDEX_STATS Testindex', 'CTXS_PRUEF_DB_IX', NULL, NULL);
END;
/
-- Aufruf J: ORT_DOSSIER_IX wie in Prüfung 5, aber ohne Fehler davor
DECLARE
  PROCEDURE p(s VARCHAR2) IS
  BEGIN
    dbms_output.put_line(s);
  END;
  PROCEDURE stx(l VARCHAR2, n NUMBER) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    ctx_report.index_stats(index_name => 'ORT_DOSSIER_IX', report => c, part_name => NULL, list_size => n, report_format => 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / '));
  END;
BEGIN
  p(' ');
  p('Aufruf J: wie Pruefung 5, Abschnitt 5, aber als eigener Aufruf ohne Fehler davor');
  stx('J1 INDEX_STATS ORT_DOSSIER_IX, part_name => NULL, list_size 20', 20);
  stx('J2 INDEX_STATS ORT_DOSSIER_IX, part_name => NULL, list_size 100', 100);
END;
/
-- Aufruf K: ein Aufruf: EST_FRAG_STATS mit normalem INDEX_STATS gemischt
DECLARE
  PROCEDURE p(s VARCHAR2) IS
  BEGIN
    dbms_output.put_line(s);
  END;
  FUNCTION fehler RETURN VARCHAR2 IS
    s VARCHAR2(32767) := REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / ');
  BEGIN
    IF INSTR(s, 'DRG-') = 0 THEN
      s := s || ' || Backtrace: ' || REPLACE(RTRIM(dbms_utility.format_error_backtrace, CHR(10)), CHR(10), ' / ');
    END IF;
    RETURN SUBSTR(s, 1, 1500);
  END;
  PROCEDURE st(l VARCHAR2, ix VARCHAR2, pt VARCHAR2, est VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    IF pt IS NULL AND est IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML');
    ELSIF pt IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML', stat_type => est);
    ELSE
      ctx_report.index_stats(index_name => ix, report => c, part_name => pt, list_size => 5, report_format => 'XML');
    END IF;
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE ti(l VARCHAR2, ix VARCHAR2, tok VARCHAR2, typ NUMBER) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.token_info(index_name => ix, token => tok, token_type => typ, report_format => 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE sz(l VARCHAR2, ix VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.index_size(ix, NULL, 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
BEGIN
  p(' ');
  p('Aufruf K: ein Aufruf: EST_FRAG_STATS mit normalem INDEX_STATS gemischt');
  st('K1 INDEX_STATS Testindex EST_FRAG_STATS', 'CTXS_PRUEF_DB_IX', NULL, 'EST_FRAG_STATS');
  st('K2 INDEX_STATS Testindex', 'CTXS_PRUEF_DB_IX', NULL, NULL);
  st('K3 INDEX_STATS Testindex EST_FRAG_STATS', 'CTXS_PRUEF_DB_IX', NULL, 'EST_FRAG_STATS');
END;
/
-- Aufruf L: ein Aufruf: Fehler, danach EST_FRAG_STATS (wie in G0?)
DECLARE
  PROCEDURE p(s VARCHAR2) IS
  BEGIN
    dbms_output.put_line(s);
  END;
  FUNCTION fehler RETURN VARCHAR2 IS
    s VARCHAR2(32767) := REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / ');
  BEGIN
    IF INSTR(s, 'DRG-') = 0 THEN
      s := s || ' || Backtrace: ' || REPLACE(RTRIM(dbms_utility.format_error_backtrace, CHR(10)), CHR(10), ' / ');
    END IF;
    RETURN SUBSTR(s, 1, 1500);
  END;
  PROCEDURE st(l VARCHAR2, ix VARCHAR2, pt VARCHAR2, est VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    IF pt IS NULL AND est IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML');
    ELSIF pt IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML', stat_type => est);
    ELSE
      ctx_report.index_stats(index_name => ix, report => c, part_name => pt, list_size => 5, report_format => 'XML');
    END IF;
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE ti(l VARCHAR2, ix VARCHAR2, tok VARCHAR2, typ NUMBER) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.token_info(index_name => ix, token => tok, token_type => typ, report_format => 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE sz(l VARCHAR2, ix VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.index_size(ix, NULL, 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
BEGIN
  p(' ');
  p('Aufruf L: ein Aufruf: Fehler, danach EST_FRAG_STATS (wie in G0?)');
  st('L1 INDEX_STATS FUNKSPRUCH_IX ohne Partition (Fehler erwartet)', 'FUNKSPRUCH_IX', NULL, NULL);
  st('L2 INDEX_STATS Testindex EST_FRAG_STATS', 'CTXS_PRUEF_DB_IX', NULL, 'EST_FRAG_STATS');
END;
/
-- Aufruf M: neuer Aufruf
DECLARE
  PROCEDURE p(s VARCHAR2) IS
  BEGIN
    dbms_output.put_line(s);
  END;
  FUNCTION fehler RETURN VARCHAR2 IS
    s VARCHAR2(32767) := REPLACE(RTRIM(dbms_utility.format_error_stack, CHR(10)), CHR(10), ' / ');
  BEGIN
    IF INSTR(s, 'DRG-') = 0 THEN
      s := s || ' || Backtrace: ' || REPLACE(RTRIM(dbms_utility.format_error_backtrace, CHR(10)), CHR(10), ' / ');
    END IF;
    RETURN SUBSTR(s, 1, 1500);
  END;
  PROCEDURE st(l VARCHAR2, ix VARCHAR2, pt VARCHAR2, est VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    IF pt IS NULL AND est IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML');
    ELSIF pt IS NULL THEN
      ctx_report.index_stats(index_name => ix, report => c, list_size => 5, report_format => 'XML', stat_type => est);
    ELSE
      ctx_report.index_stats(index_name => ix, report => c, part_name => pt, list_size => 5, report_format => 'XML');
    END IF;
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE ti(l VARCHAR2, ix VARCHAR2, tok VARCHAR2, typ NUMBER) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.token_info(index_name => ix, token => tok, token_type => typ, report_format => 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
  PROCEDURE sz(l VARCHAR2, ix VARCHAR2) IS
    c CLOB;
    t NUMBER := dbms_utility.get_time;
  BEGIN
    c := ctx_report.index_size(ix, NULL, 'XML');
    p(RPAD(l, 72) || 'ok, ' || (dbms_utility.get_time - t) * 10 || ' ms, ' || dbms_lob.getlength(c) || ' Zeichen');
  EXCEPTION WHEN OTHERS THEN
    p(RPAD(l, 72) || fehler);
  END;
BEGIN
  p(' ');
  p('Aufruf M: neuer Aufruf');
  st('M1 INDEX_STATS Testindex', 'CTXS_PRUEF_DB_IX', NULL, NULL);
END;
/
BEGIN
  dbms_output.put_line(' ');
  dbms_output.put_line('Pruefung 7 fertig.');
END;
/
