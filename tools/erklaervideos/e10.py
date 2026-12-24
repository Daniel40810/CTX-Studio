"""E10 „SQL-Konsole“ – das Drehbuch."""
from helfer import *
B=Buch('e10'); F=B.F
t0=B.anfang('E10','SQL-Konsole','Ausführen  ·  Vorlagen  ·  Volltext und SQL  ·  PL/SQL  ·  Fehlermeldung')
F.platte(0,'start'); F.mz=[(-2,-1,(900,600))]
EDITOR=(690,370,1.6); BEIDE=(700,500,1.42); UNTEN=(640,600,1.6)
def weg(t,x=1080,y=330,d=.5): F.mz.append((t,t+d,(x,y)))
def start(t,name,fade=.35):
    """Strg+Eingabe bei t."""
    F.taste(t-.7,t+.8,'Strg','Eingabe'); F.platte(t-.15,'vor_'+name); F.platte(t+.1,name,fade=fade)
# ---- 1 Ausführen
t=t0-.1; F.kapitel(t0,'Ausführen'); e=F.sprich(t,'s10'); F.kamera(t,1.0,*EDITOR); F.heb(t+1.0,t+2.6,'anweisung',5,.4); F.klick(t+3.0,'cursor',.7,.7); weg(t+3.4); start(t+4.1,'alle'); F.kamera(t+3.9,1.0,*BEIDE); F.heb(t+4.9,e+.5,[252,527,622,246],4,.4)
# ---- 2 Vorlagen
t=e+1.2; F.kapitel(t,'Vorlagen'); F.kamera(t-.4,1.0,*EDITOR); e=F.sprich(t,'s20'); F.heb(t+.1,t+1.4,[251,407,760,40],3,.45); B.klicke(t+2.0,'vorlage',.7); weg(t+2.5); F.heb(t+2.6,e+.3,'angehaengt',5,.4)
t=e+.6; e=F.sprich(t,'s21'); start(t+1.2,'fehler'); F.kamera(t+1.2,1.0,*BEIDE); F.heb(t+2.3,e+.5,'fehlerzeilen',4,.4)
# ---- 3 Volltext und SQL
t=e+1.2; F.kapitel(t,'Volltext und SQL'); F.kamera(t-.4,1.0,*EDITOR); z=F.reihe(t+.2,'tippen_kategorien',13); e=F.sprich(t,'s30'); F.heb(max(z+.2,t+2.7),e-.3,'contains',4,.4); g=max(e+.3,z+1.2); start(g,'kategorien'); F.kamera(g,1.0,*BEIDE)
t=g+1.0; e=F.sprich(t,'s31'); F.heb(t+.1,t+1.5,'vorn',4,.45); F.kamera(t+1.6,1.1,930,430,1.25); F.maus(t+3.0,'csv',.9); F.heb(t+2.8,e+.5,'csv',4,.45)
# ---- 4 PL/SQL
t=e+1.2; F.kapitel(t,'PL/SQL'); weg(t-.2,1080,400,.6); F.kamera(t-.4,1.0,*EDITOR); z=F.reihe(t+.1,'tippen_block',13); e=F.sprich(t,'s40'); g=max(z+.5,t+3.0); start(g,'ausgabe'); F.kamera(g,1.0,*BEIDE); F.heb(g+.9,max(e,g+2.6)+.9,[262,580,141,73],5,.35)
# ---- 5 Fehlermeldung
t=max(e,g+2.6)+1.7; F.kapitel(t,'Fehlermeldung'); F.kamera(t-.4,1.0,*BEIDE); z=F.reihe(t+.1,'tippen_falsch',12); e=F.sprich(t,'s50'); g=max(z+.4,t+1.7); start(g,'meldung'); F.heb(g+.7,e+.4,'meldungszeilen',5,.35); F.heb(e+.7,e+2.5,'falsch',4,.35)
p1=e+3.2; F.kamera(p1-.6,.8,*GANZ)
ABSPANN=B.ende(p1,[(('Strg','Eingabe'),'Anweisung unter dem Cursor'),(('Vorlagen',),'fertige Abfragen zum Anpassen'),(('CSV',),'speichert das Ergebnis')],'E01 bis E10  ·  docs/videos',kopf='DIE GANZE REIHE')
BESCHREIBUNG=dict(titel='SQL-Konsole',staffel='3 - Vertiefen',stand='CTX Studio Deluxe 1.0',erstellt='2026-12-24',
 schlagworte=['Oracle Text','SQL','PL/SQL','CONTAINS','CTX_QUERY','COUNT_HITS','CTX_USER_INDEXES','CTX_USER_INDEX_ERRORS','DBMS_OUTPUT','Vorlagen','CSV','DRG-50901'],
 kurz=['Das Video zeigt die SQL-Konsole von CTX Studio: Anweisungen ausführen, Vorlagen nutzen, die Volltextsuche mit','gewöhnlichem SQL verbinden, PL/SQL mit Ausgabe laufen lassen und eine Fehlermeldung lesen.'],
 schritte=['Links „SQL-Konsole“ wählen und den Cursor in eine Anweisung setzen.','Strg+Eingabe führt genau diese Anweisung aus; ist Text markiert, nur die Auswahl. Leerzeilen trennen die Anweisungen.','Ein Klick auf eine Vorlage hängt sie unten an und setzt den Cursor hinein. „Lexer DE“, „Wordlist“ und „Stoplist“ legen etwas an, wenn sie ausgeführt werden.','CONTAINS lässt sich mit JOIN, GROUP BY und allem anderen verbinden. Mit SCORE(1) kommen die Punkte dazu.','„CSV“ speichert das Ergebnis als Datei, die Excel öffnet.','PL/SQL läuft genauso. Was DBMS_OUTPUT schreibt, steht im Reiter „Ausgabe“, solange das Häkchen „DBMS_OUTPUT“ gesetzt ist.','Bei einem Fehler zeigt „Ausgabe“ die Meldung von Oracle. DRG-50901 nennt die Spalte im Suchausdruck, an der er nicht weiterging.','„Max. Zeilen“ begrenzt, wie viele Zeilen gelesen werden; „Abbrechen“ stoppt eine lange Abfrage.'],
 tasten=[('Strg+Eingabe','Anweisung unter dem Cursor oder Auswahl ausführen')],
 siehe=['E02 Suchen im Query-Labor','E07 Index pflegen','E08 Klassifikation'],
 nachweise=SCHLUSS)
if __name__=='__main__': B.zeig(p1)
