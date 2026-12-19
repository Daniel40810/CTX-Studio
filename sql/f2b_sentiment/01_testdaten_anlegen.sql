-- =====================================================================
-- CTX Studio Deluxe - Stufe F2b (Sentiment), Prüfung 1 von 4
-- Testdaten und Test-Indizes anlegen
-- ---------------------------------------------------------------------
-- Legt an (alles mit Präfix CTXS_PRUEF_SA, entfernt mit 04_aufraeumen.sql):
--   CTXS_PRUEF_SA        40 Dokumente: 24 Training (10 positiv, 10 negativ,
--                        4 neutral), 12 Test englisch, 4 Test deutsch.
--                        TEXT und TEXT_B enthalten denselben Text.
--   CTXS_PRUEF_SA_IX     CONTEXT auf TEXT mit AUTO_LEXER
--                        -> Standard-Klassifizierer (Prüfung 2)
--   CTXS_PRUEF_SA_B_IX   CONTEXT auf TEXT_B mit BASIC_LEXER
--                        -> eigene Klassifizierer (Prüfung 3); laut Oracle-Doku
--                           sollen trainierte Klassifizierer KEIN AUTO_LEXER nutzen
--   CTXS_PRUEF_SA_KAT    Soll-Kategorie je Trainingsdokument, Spalte KATEGORIE
--                        nach Oracle-Doku: 1 positiv, 2 negativ, 0 neutral
--   CTXS_PRUEF_SA_LBL_*  Views mit anderen Label-Schemata (Spalten DOC_ID, K)
--   CTXS_PRUEF_SA_OBJ    merkt sich, was SA_TRAIN_MODEL anlegt (fürs Aufräumen)
--   CTXS_PRUEF_OUT       Ergebniszeilen (N, TXT) der Prüfungen 2 und 3
--
-- Ausführen: Cursor in den Block setzen (nichts markieren), Strg+Enter in
-- der SQL-Konsole - oder F5 in SQL Developer. Gibt es schon Testobjekte,
-- bricht der Block ab: dann zuerst 04_aufraeumen.sql.
-- Danach NEU VERBINDEN und mit 02 weitermachen.
-- =====================================================================

DECLARE
  n_alt NUMBER;
  n_doc NUMBER := 0;
  n_err NUMBER;
  PROCEDURE doc(p_id NUMBER, p_rolle VARCHAR2, p_sprache VARCHAR2, p_stimmung VARCHAR2,
                p_titel VARCHAR2, p_text VARCHAR2) IS
  BEGIN
    EXECUTE IMMEDIATE 'INSERT INTO ctxs_pruef_sa (id, rolle, sprache, stimmung, titel, text, text_b) '
                   || 'VALUES (:1, :2, :3, :4, :5, :6, :7)'
      USING p_id, p_rolle, p_sprache, p_stimmung, p_titel, p_text, p_text;
    n_doc := n_doc + 1;
  END;
  PROCEDURE lbl(p_name VARCHAR2, p_ausdruck VARCHAR2, p_filter VARCHAR2) IS
  BEGIN
    EXECUTE IMMEDIATE 'CREATE VIEW ' || p_name || ' AS SELECT doc_id, ' || p_ausdruck
                   || ' k FROM ctxs_pruef_sa_kat' || p_filter;
  END;
BEGIN
  SELECT COUNT(*) INTO n_alt FROM user_objects
   WHERE object_name LIKE 'CTXS\_PRUEF\_SA%' ESCAPE '\';
  IF n_alt > 0 THEN
    raise_application_error(-20001, 'Es gibt schon ' || n_alt
      || ' Objekte CTXS_PRUEF_SA* - zuerst 04_aufraeumen.sql ausfuehren.');
  END IF;
  -- Tabellen --------------------------------------------------------------
  EXECUTE IMMEDIATE q'[CREATE TABLE ctxs_pruef_sa (
      id       NUMBER        CONSTRAINT ctxs_pruef_sa_pk PRIMARY KEY,
      rolle    VARCHAR2(5)   NOT NULL CONSTRAINT ctxs_pruef_sa_ck1 CHECK (rolle IN ('TRAIN', 'TEST')),
      sprache  VARCHAR2(10)  NOT NULL,
      stimmung VARCHAR2(8)   NOT NULL CONSTRAINT ctxs_pruef_sa_ck2
                             CHECK (stimmung IN ('positiv', 'negativ', 'neutral', 'gemischt')),
      titel    VARCHAR2(60),
      text     VARCHAR2(1000),
      text_b   VARCHAR2(1000))]';
  EXECUTE IMMEDIATE q'[CREATE TABLE ctxs_pruef_sa_kat (
      doc_id    NUMBER      NOT NULL CONSTRAINT ctxs_pruef_sa_kat_fk REFERENCES ctxs_pruef_sa (id),
      kategorie NUMBER      NOT NULL,
      stimmung  VARCHAR2(8) NOT NULL,
      CONSTRAINT ctxs_pruef_sa_kat_uk UNIQUE (doc_id))]';
  EXECUTE IMMEDIATE q'[CREATE TABLE ctxs_pruef_sa_obj (
      objekt_typ  VARCHAR2(30),
      objekt_name VARCHAR2(128),
      schritt     VARCHAR2(60),
      zeit        DATE DEFAULT SYSDATE)]';
  BEGIN
    EXECUTE IMMEDIATE 'CREATE TABLE ctxs_pruef_out (n NUMBER, txt VARCHAR2(4000))';
  EXCEPTION WHEN OTHERS THEN
    IF SQLCODE <> -955 THEN RAISE; END IF;   -- gibt es schon: weiterverwenden
  END;
  -- Training positiv ------------------------------------------------------
  doc(1,  'TRAIN', 'english', 'positiv', 'Lob Faehre',
      'The ferry to the island was punctual and clean. The crew was friendly and helpful. A wonderful trip, we will come back.');
  doc(2,  'TRAIN', 'english', 'positiv', 'Lob Hafentour',
      'Excellent harbour tour! The guide was funny and knowledgeable, and the view of the lighthouse was beautiful.');
  doc(3,  'TRAIN', 'english', 'positiv', 'Lob Bootsfahrt',
      'Great experience on the boat. Comfortable seats, tasty fish rolls and a very friendly captain.');
  doc(4,  'TRAIN', 'english', 'positiv', 'Lob Robbentour',
      'We loved the seal watching trip. The staff was kind, everything was well organised and the weather was perfect.');
  doc(5,  'TRAIN', 'english', 'positiv', 'Lob Leuchtturm',
      'The lighthouse museum is fantastic. Lovely exhibits, helpful staff and a beautiful view from the top.');
  doc(6,  'TRAIN', 'english', 'positiv', 'Lob Kabine',
      'Our cabin on the ferry was spotless and cosy. Breakfast was delicious. Highly recommended.');
  doc(7,  'TRAIN', 'english', 'positiv', 'Lob Strandtag',
      'A perfect day at the coast. The beach was clean, the sunset was amazing and the hotel staff was very friendly.');
  doc(8,  'TRAIN', 'english', 'positiv', 'Lob Segelkurs',
      'The sailing course was brilliant. Patient instructors, a safe boat and a lot of fun. I would happily book again.');
  doc(9,  'TRAIN', 'english', 'positiv', 'Lob Hafenrestaurant',
      'Superb service at the harbour restaurant. Fresh fish, friendly waiters and a pleasant atmosphere.');
  doc(10, 'TRAIN', 'english', 'positiv', 'Lob Inselwanderung',
      'The island hike was wonderful. Well marked paths, beautiful dunes and a cheerful guide.');
  -- Training negativ ------------------------------------------------------
  doc(11, 'TRAIN', 'english', 'negativ', 'Klage Faehre',
      'The ferry was late again and the cabin was dirty. The staff was rude and unhelpful. A terrible trip.');
  doc(12, 'TRAIN', 'english', 'negativ', 'Klage Hafentour',
      'Awful harbour tour. The guide was boring, the boat was overcrowded and we could not see anything.');
  doc(13, 'TRAIN', 'english', 'negativ', 'Klage Bootsfahrt',
      'Horrible experience on the boat. Broken seats, cold food and an unfriendly captain.');
  doc(14, 'TRAIN', 'english', 'negativ', 'Klage Robbentour',
      'The seal watching trip was a disappointment. Nobody explained anything, it was chaotic and far too expensive.');
  doc(15, 'TRAIN', 'english', 'negativ', 'Klage Leuchtturm',
      'The lighthouse museum is a waste of money. Dusty rooms, closed exhibits and rude staff.');
  doc(16, 'TRAIN', 'english', 'negativ', 'Klage Kabine',
      'Our cabin was filthy and noisy. Breakfast was disgusting. Never again.');
  doc(17, 'TRAIN', 'english', 'negativ', 'Klage Strandtag',
      'A miserable day at the coast. The beach was full of rubbish, the hotel was dirty and the staff ignored us.');
  doc(18, 'TRAIN', 'english', 'negativ', 'Klage Segelkurs',
      'The sailing course was a disaster. Impatient instructors, an unsafe boat and no fun at all. Avoid it.');
  doc(19, 'TRAIN', 'english', 'negativ', 'Klage Hafenrestaurant',
      'Terrible service at the harbour restaurant. Stale fish, slow waiters and an unpleasant smell.');
  doc(20, 'TRAIN', 'english', 'negativ', 'Klage Inselwanderung',
      'The island hike was awful. No signs, muddy paths and a grumpy guide.');
  -- Training neutral (Kategorie 0) ---------------------------------------
  doc(21, 'TRAIN', 'english', 'neutral', 'Info Fahrplan',
      'The ferry leaves the harbour at nine and arrives on the island at eleven. Tickets are sold at the terminal.');
  doc(22, 'TRAIN', 'english', 'neutral', 'Info Leuchtturm',
      'The lighthouse is 40 metres high and was built in 1906. The museum opens at ten.');
  doc(23, 'TRAIN', 'english', 'neutral', 'Info Schiff',
      'The boat has two decks and room for 120 passengers. Bicycles are allowed.');
  doc(24, 'TRAIN', 'english', 'neutral', 'Info Restaurant',
      'The harbour restaurant serves fish and potatoes. It is located next to the ferry terminal.');
  -- Test englisch (nicht in CTXS_PRUEF_SA_KAT) ----------------------------
  doc(101, 'TEST', 'english', 'positiv', 'Test Lob Faehre',
      'The crew on the ferry was friendly and the crossing was wonderful. Clean decks and a beautiful view.');
  doc(102, 'TEST', 'english', 'positiv', 'Test Lob Abend',
      'Delicious fish, helpful waiters and a lovely sunset. An excellent evening at the harbour.');
  doc(103, 'TEST', 'english', 'positiv', 'Test Lob Inseltour',
      'The guide was brilliant and the island tour was perfect. Highly recommended.');
  doc(104, 'TEST', 'english', 'positiv', 'Test Lob Kabine',
      'Comfortable cabin, friendly staff and a fantastic breakfast. We will happily book again.');
  doc(105, 'TEST', 'english', 'negativ', 'Test Klage Faehre',
      'The ferry was late, the decks were dirty and the crew was rude. A horrible crossing.');
  doc(106, 'TEST', 'english', 'negativ', 'Test Klage Abend',
      'Cold fish, slow waiters and an awful smell. A terrible evening at the harbour.');
  doc(107, 'TEST', 'english', 'negativ', 'Test Klage Inseltour',
      'The guide was boring and the island tour was a disaster. Avoid it.');
  doc(108, 'TEST', 'english', 'negativ', 'Test Klage Kabine',
      'Noisy cabin, unfriendly staff and a disgusting breakfast. Never again.');
  doc(109, 'TEST', 'english', 'neutral', 'Test Info Faehre',
      'The ferry departs at noon. The crossing to the island takes two hours.');
  doc(110, 'TEST', 'english', 'gemischt', 'Test gemischt',
      'The fish was excellent and the crew was friendly, but the ferry was late and the cabin was dirty.');
  doc(111, 'TEST', 'english', 'positiv', 'Test Lob lang',
      'What a wonderful holiday on the island. The ferry was punctual, clean and comfortable, and the crew was '
   || 'friendly and helpful. Our hotel was lovely, the staff was kind and the breakfast was delicious. The '
   || 'lighthouse tour was fantastic and the view from the top was absolutely beautiful. The beaches were clean '
   || 'and the sunsets were amazing. We enjoyed every single day and we will definitely come back. Highly recommended!');
  doc(112, 'TEST', 'english', 'negativ', 'Test Klage lang',
      'What a terrible holiday on the island. The ferry was late, dirty and overcrowded, and the crew was rude '
   || 'and unhelpful. Our hotel was awful, the staff was unfriendly and the breakfast was disgusting. The '
   || 'lighthouse tour was boring and the view was ruined by fog and rubbish. The beaches were filthy and the '
   || 'weather was miserable. We hated every single day and we will never come back. Avoid it!');
  -- Test deutsch (Umlaute als UNISTR, damit die Kodierung der Datei egal ist)
  doc(201, 'TEST', 'german', 'positiv', 'DE Lob Faehre',
      UNISTR('Die F\00E4hre war p\00FCnktlich und sauber. Die Besatzung war sehr freundlich und die \00DCberfahrt war wunderbar.'));
  doc(202, 'TEST', 'german', 'negativ', 'DE Klage Faehre',
      UNISTR('Die F\00E4hre war wieder versp\00E4tet und die Kabine war schmutzig. Das Personal war unh\00F6flich. Eine schreckliche Reise.'));
  doc(203, 'TEST', 'german', 'positiv', 'DE Lob Leuchtturm',
      UNISTR('Ein herrlicher Tag am Leuchtturm. Tolle Aussicht, eine nette F\00FChrung und leckerer Fisch.'));
  doc(204, 'TEST', 'german', 'negativ', 'DE Klage Hafen',
      'Ein furchtbarer Tag am Hafen. Kalter Fisch, lange Wartezeiten und unfreundliche Kellner.');
  -- Kategorien nach Oracle-Doku: 1 positiv, 2 negativ, 0 neutral -----------
  EXECUTE IMMEDIATE q'[INSERT INTO ctxs_pruef_sa_kat (doc_id, kategorie, stimmung)
      SELECT id, CASE stimmung WHEN 'positiv' THEN 1 WHEN 'negativ' THEN 2 ELSE 0 END, stimmung
        FROM ctxs_pruef_sa WHERE rolle = 'TRAIN']';
  COMMIT;
  -- Label-Varianten für Prüfung 3 (Spalten DOC_ID, K) ----------------------
  lbl('ctxs_pruef_sa_lbl_12',  q'[CASE stimmung WHEN 'positiv' THEN 1 ELSE 2 END]',
      q'[ WHERE stimmung IN ('positiv', 'negativ')]');
  lbl('ctxs_pruef_sa_lbl_21',  q'[CASE stimmung WHEN 'positiv' THEN 2 ELSE 1 END]',
      q'[ WHERE stimmung IN ('positiv', 'negativ')]');
  lbl('ctxs_pruef_sa_lbl_10',  q'[CASE stimmung WHEN 'positiv' THEN 1 ELSE 0 END]',
      q'[ WHERE stimmung IN ('positiv', 'negativ')]');
  lbl('ctxs_pruef_sa_lbl_pm',  q'[CASE stimmung WHEN 'positiv' THEN 1 ELSE -1 END]',
      q'[ WHERE stimmung IN ('positiv', 'negativ')]');
  lbl('ctxs_pruef_sa_lbl_123', q'[CASE stimmung WHEN 'positiv' THEN 1 WHEN 'negativ' THEN 2 ELSE 3 END]',
      NULL);
  lbl('ctxs_pruef_sa_lbl_txt', q'[CASE stimmung WHEN 'positiv' THEN 'positive' ELSE 'negative' END]',
      q'[ WHERE stimmung IN ('positiv', 'negativ')]');
  lbl('ctxs_pruef_sa_lbl_1',   '1',
      q'[ WHERE stimmung IN ('positiv', 'negativ')]');
  -- Indizes ---------------------------------------------------------------
  ctx_ddl.create_preference('CTXS_PRUEF_SA_AUTOLEX', 'AUTO_LEXER');
  EXECUTE IMMEDIATE q'[CREATE INDEX ctxs_pruef_sa_ix ON ctxs_pruef_sa (text)
      INDEXTYPE IS ctxsys.context PARAMETERS ('LEXER ctxs_pruef_sa_autolex')]';
  ctx_ddl.drop_preference('CTXS_PRUEF_SA_AUTOLEX');
  ctx_ddl.create_preference('CTXS_PRUEF_SA_BASLEX', 'BASIC_LEXER');
  EXECUTE IMMEDIATE q'[CREATE INDEX ctxs_pruef_sa_b_ix ON ctxs_pruef_sa (text_b)
      INDEXTYPE IS ctxsys.context PARAMETERS ('LEXER ctxs_pruef_sa_baslex')]';
  ctx_ddl.drop_preference('CTXS_PRUEF_SA_BASLEX');
  SELECT COUNT(*) INTO n_err FROM ctx_user_index_errors
   WHERE err_index_name IN ('CTXS_PRUEF_SA_IX', 'CTXS_PRUEF_SA_B_IX');
  dbms_output.put_line('Pruefung 1 fertig: ' || n_doc || ' Dokumente, Indizes CTXS_PRUEF_SA_IX (AUTO_LEXER) und '
    || 'CTXS_PRUEF_SA_B_IX (BASIC_LEXER), Indexfehler: ' || n_err || '.');
  dbms_output.put_line('Jetzt neu verbinden und 02_standard_klassifizierer.sql ausfuehren.');
EXCEPTION WHEN OTHERS THEN
  dbms_output.put_line('Abbruch: ' || SQLERRM);
  dbms_output.put_line('Reste mit 04_aufraeumen.sql entfernen, dann erneut starten.');
  BEGIN ctx_ddl.drop_preference('CTXS_PRUEF_SA_AUTOLEX'); EXCEPTION WHEN OTHERS THEN NULL; END;
  BEGIN ctx_ddl.drop_preference('CTXS_PRUEF_SA_BASLEX'); EXCEPTION WHEN OTHERS THEN NULL; END;
  RAISE;
END;
/
