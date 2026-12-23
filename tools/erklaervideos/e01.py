"""E01 „Rundgang“ – das Drehbuch."""
from helfer import *
B=Buch('e01'); F=B.F
t0=B.anfang('E01','Rundgang','Verbinden  ·  Startseite  ·  Bereiche  ·  Protokoll')
F.platte(0,'start'); F.mz=[(-2,-1,(900,600))]
def weg(t,x=1180,y=640,d=.5): F.mz.append((t,t+d,(x,y)))
def geh(t,n,d=.6): B.klicke(t,n,d,.3)
# ---- 1 Verbinden
t=t0-.1; F.kapitel(t0,'Verbinden'); e=F.sprich(t,'s10'); F.kamera(t-.1,1.0,600,300,1.45); F.heb(t+.3,t+1.4,'profil',4,.4); geh(t+2.0,'anmelden',.7); F.kamera(t+2.3,.8,768,432,1.6)
z=F.reihe(t+3.0,'kennwort',10); geh(max(z,e)+.35,'weiter',.6); t=max(z,e)+.35; F.platte(t+.45,'verbunden',fade=.4); F.kamera(t+.3,1.1,*GANZ)
t+=1.2; weg(t-.5); e=F.sprich(t,'s11'); F.heb(t+.4,t+3.2,'kennzahlen',5,.4); F.heb(t+3.4,e+.4,'umgebung',5,.4)
# ---- 2 Indizieren
t=e+.9; F.kapitel(t,'Indizieren'); F.platte(t-.2,'bereit'); e=F.sprich(t,'s20'); F.heb(t+.1,t+1.5,'leiste',4,.4); geh(t+1.9,'index',.7); weg(t+2.5); F.kamera(t+2.5,1.2,850,470,1.25)
t=e+.7; F.kamera(t-.5,.8,*GANZ); e=F.sprich(t,'s21'); geh(t+.4,'prefs'); weg(t+.9); F.kamera(t+1.2,1.2,870,560,1.45)
# ---- 3 Suchen
t=e+.9; F.kapitel(t,'Suchen'); F.kamera(t-.5,.8,*GANZ); e=F.sprich(t,'s30'); geh(t+.4,'query'); weg(t+.9); F.kamera(t+1.1,1.1,835,640,1.28)
t=max(e,t+2.8)+.7; F.kamera(t-.5,.8,*GANZ); e=F.sprich(t,'s31'); geh(t+.4,'docs'); weg(t+.9); F.kamera(t+1.1,1.1,860,560,1.45)
t=e+.8; F.kamera(t-.5,.8,*GANZ); e=F.sprich(t,'s32'); geh(t+.4,'thes'); weg(t+.9,1230,700); F.kamera(t+1.1,1.1,820,530,1.5)
# ---- 4 Auswerten
t=e+1.0; F.kapitel(t,'Auswerten'); F.kamera(t-.5,.8,*GANZ); e=F.sprich(t,'s40'); geh(t+.4,'classify'); weg(t+.9); geh(t+2.75,'textanalyse'); weg(t+3.3,1180,700)
t=e+.8; e=F.sprich(t,'s41'); geh(t+.4,'dashboard'); weg(t+.9,1180,800); F.kamera(t+1.1,1.1,862,440,1.22)
# ---- 5 Werkzeuge
t=e+.9; F.kapitel(t,'Werkzeuge'); F.kamera(t-.5,.8,*GANZ); e=F.sprich(t,'s50'); geh(t+.4,'console'); weg(t+.9)
t=max(e,t+2.6)+.6; e=F.sprich(t,'s51',oben=True); geh(t+.7,'protokoll',.8); weg(t+1.3,1180,560); F.kamera(t+1.2,1.1,775,640,1.4); F.heb(t+2.0,e+.6,'mitschrift',4,.4)
p1=e+1.2; F.kamera(p1-.6,.8,*GANZ)
ABSPANN=B.ende(p1,[(('Verbinden',),'Profil wählen, Passwort eingeben'),(('Leiste links',),'zwischen den Bereichen wechseln'),(('Protokoll',),'jeden Befehl an Oracle sehen')],'E02  ·  Suchen im Query-Labor')
BESCHREIBUNG=dict(titel='Rundgang',staffel='1 - Einstieg',stand='CTX Studio Deluxe 1.0',erstellt='2026-12-24',
 schlagworte=['Oracle Text','CTXSYS','Verbinden','Profil','Startseite','Umgebungscheck','Index-Manager','Preferences','Query-Labor','Dokumente','Thesaurus','Klassifikation','Textanalyse','Dashboard','SQL-Konsole','Protokoll'],
 kurz=['Das Video verbindet CTX Studio mit der Datenbank, erklärt die Startseite und führt einmal durch alle','Bereiche: vom Index-Manager über die Suche bis zum Protokoll.'],
 schritte=['Oben das Profil wählen, auf „Verbinden“ klicken und das Passwort eingeben.','Auf der Startseite stehen die Zahl der Indizes, der Dokumente, der ausstehenden Änderungen und der Fehler. Der Umgebungscheck rechts zeigt, ob Version und Rechte stimmen.','Links den Bereich wechseln. „Index-Manager“: alle Indizes mit Zustand und Einstellungen. „Preferences“: wie Oracle Text die Texte liest.','„Query-Labor“: suchen. „Dokumente“: was Oracle Text in einem Dokument gefunden hat. „Thesaurus“: verwandte Wörter.','„Klassifikation“: Texte nach Themen ordnen. „Textanalyse“: Namen, Datum und Stimmung erkennen. „Dashboard“: Größe, Pflegezustand und Fehler aller Indizes.','„SQL-Konsole“: eigene Befehle ausführen.','Unten rechts „Protokoll“ anklicken: Es zeigt jeden Befehl an Oracle. „Session-Script“ speichert die ändernden Befehle der Sitzung.'],
 tasten=[('Enter','im Fenster „Anmeldung“: verbinden'),('Esc','Fenster schließen, ohne zu verbinden')],
 siehe=['E02 Suchen im Query-Labor','E03 Index anlegen','E07 Index pflegen'],
 nachweise=SCHLUSS)
if __name__=='__main__': B.zeig(p1)
