"""E03 „Index anlegen“ – das Drehbuch."""
from helfer import *
B=Buch('e03'); F=B.F
t0=B.anfang('E03','Index anlegen','Tabelle  ·  Name  ·  Preferences  ·  Sync  ·  Anlegen')
F.platte(0,'liste'); F.mz=[(-2,-1,(900,600))]
OBEN=(600,330,1.55); MITTE=(700,520,1.35); BEFEHL=(985,330,1.6); DIALOG=(768,432,1.25)
def weg(t,x=1010,y=640,d=.5): F.mz.append((t,t+d,(x,y)))
# ---- 1 Tabelle und Name
t=t0-.1; F.kapitel(t0,'Tabelle und Name'); e=F.sprich(t,'s10'); F.kamera(t+.2,1.0,860,320,1.35); B.klicke(t+2.0,'neu',.8,.3); F.kamera(t+2.3,1.0,*DIALOG)
t=max(e,t+3.3)+.5; e=F.sprich(t,'s11',x=1060); F.kamera(t-.1,1.0,*OBEN); B.waehle('tabelle_wahl',t+.9,t+1.8,t+2.6); weg(t+3.0,960,430); F.heb(t+3.9,e+.3,[361,300,362,40],3,.4)
t=e+.5; e=F.sprich(t,'s12'); F.klick(t+.3,'name',.6,.3); F.platte(t+.4,'name_markiert'); z=F.reihe(t+.9,'name_tippen',13); weg(z+.1,960,430)
# ---- 2 Preferences
t=max(e,z)+.8; F.kapitel(t,'Preferences'); e=F.sprich(t,'s20'); F.kamera(t-.2,1.1,*BEFEHL); F.heb(t+.7,e+.2,[764,168,492,160],4,.4)
t=e+.6; F.kamera(t-.3,1.1,*MITTE); e=F.sprich(t,'s21'); B.waehle('lexer',t+.9,t+1.7,t+2.5); weg(t+2.9); F.heb(t+3.3,e+.4,[764,168,492,160],4,.35)
t=e+.6; e=F.sprich(t,'s22'); B.waehle('wortliste',t+.4,t+1.1,t+1.7,.25); B.waehle('stoppwoerter',t+3.0,t+3.7,t+4.3,.25); weg(t+4.7); F.kamera(t+5.1,1.0,*BEFEHL)
# ---- 3 Sync
t=max(e,t+6.2)+.9; F.kapitel(t,'Sync'); e=F.sprich(t,'s30'); F.platte(t-.1,'unten',fade=.45); F.kamera(t-.3,1.1,*MITTE); B.waehle('sync',t+1.7,t+2.8,t+3.6); weg(t+4.0); F.kamera(t+4.2,1.0,*BEFEHL); F.heb(t+4.9,e+.7,[934,274,160,16],3,.4)
# ---- 4 Anlegen
t=e+1.2; F.kapitel(t,'Anlegen'); e=F.sprich(t,'s40'); F.kamera(t-.4,.9,*DIALOG); B.klicke(t+1.0,'anlegen',.8,.25); F.platte(t+1.5,'angelegt',fade=.35); F.kamera(t+1.4,1.0,*GANZ)
t=max(e,t+2.2)+.5; weg(t-.4,1100,640); e=F.sprich(t,'s41'); F.kamera(t+.1,1.2,760,560,1.3); F.heb(t+.4,t+1.7,'zeile',4,.4); F.heb(t+1.9,e+.3,'dokumente',4,.4)
t=e+.6; F.kamera(t-.3,1.0,850,420,1.2); e=F.sprich(t,'s42'); F.heb(t+.1,t+1.3,[846,249,86,516],3,.4); F.heb(t+1.5,e+.7,'synchron',4,.4)
p1=e+1.3; F.kamera(p1-.6,.8,*GANZ)
ABSPANN=B.ende(p1,[(('Neu',),'öffnet den Assistenten'),(('Bei COMMIT',),'neue Zeilen sofort im Index'),(('Sync',),'holt neue Zeilen nach')],'E04  ·  Dokumente')
BESCHREIBUNG=dict(titel='Index anlegen',staffel='1 - Einstieg',stand='CTX Studio Deluxe 1.0',erstellt='2026-12-24',
 schlagworte=['Oracle Text','CTXSYS','Index-Manager','CREATE INDEX','CONTEXT','Assistent','Preferences','Lexer','Wordlist','Stoplist','SYNC','ON COMMIT','DDL-Vorschau'],
 kurz=['Das Video legt im Index-Manager von CTX Studio mit dem Assistenten einen Index für Oracle Text an:','Tabelle, Name, deutsche Spracheinstellungen und der Zeitpunkt, zu dem neue Zeilen in den Index kommen.'],
 schritte=['Links „Index-Manager“ wählen und oben auf „Neu“ klicken.','Bei „Tabelle / View“ die Tabelle wählen, hier LOGBUCH_EINTRAG. Die Textspalte schlägt der Assistent vor.','Bei „Indexname“ den Namen eintragen, hier LOGBUCH_EINTRAG_IX. Der Vorschlag richtet sich nach der ersten Tabelle der Liste.','Rechts den Befehl mitlesen; „DDL kopieren“ legt ihn in die Zwischenablage.','Bei „Lexer“, „Wordlist“ und „Stoplist“ die Einstellungen für deutsche Texte wählen.','Weiter unten bei „Sync“ einstellen, wann neue Zeilen in den Index kommen: „Bei COMMIT“, zeitgesteuert oder von Hand.','„Index anlegen“ anklicken. Der neue Index steht danach in der Liste.','Bei Indizes mit MANUAL in der Spalte „Sync“ holt der Knopf „Sync“ neue Zeilen nach.'],
 tasten=[('Enter','im Assistenten: Index anlegen'),('Esc','Assistent schließen, ohne etwas anzulegen')],
 siehe=['E02 Suchen im Query-Labor','E05 Preferences','E07 Index pflegen'],
 nachweise=SCHLUSS[:2]+['Der Index LOGBUCH_EINTRAG_IX wurde für das Video nicht wirklich angelegt; seine Anzeige ist aus','aufgezeichneten Antworten zusammengesetzt (Zeilenzahl der Tabelle, Einstellungen von MELDUNG_IX).']+SCHLUSS[2:])
if __name__=='__main__': B.zeig(p1)
