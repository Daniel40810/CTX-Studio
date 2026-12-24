"""E04 „Dokumente“ – das Drehbuch."""
from helfer import *
B=Buch('e04'); F=B.F
t0=B.anfang('E04','Dokumente','Word und PDF  ·  Tokens  ·  Markup  ·  Snippet  ·  Probleme')
F.platte(0,'start'); F.mz=[(-2,-1,(900,600))]
LISTE=(600,440,1.4); TEXT=(850,440,1.45); RECHTS=(1010,470,1.3)
def weg(t,x=1090,y=700,d=.5): F.mz.append((t,t+d,(x,y)))
# ---- 1 Öffnen
t=t0-.1; F.kapitel(t0,'Dokument öffnen'); e=F.sprich(t,'s10',x=1300); F.kamera(t,1.0,*LISTE); B.waehle('index',t+.8,t+1.6,t+2.2); weg(t+2.6); F.heb(t+2.9,e+.5,'liste',4,.4)
t=max(e,t+3.9)+.7; e=F.sprich(t,'s11'); B.klicke(t+.5,'word',.7); weg(t+1.0,1060,690); F.kamera(t+.9,1.0,*TEXT)
t=e+.6; e=F.sprich(t,'s12'); B.klicke(t+.6,'html',.6); weg(t+1.1,1060,690)
# ---- 2 Tokens
t=e+.9; F.kapitel(t,'Wörter im Index'); e=F.sprich(t,'s20'); B.klicke(t+.5,'tokens',.7); weg(t+1.0,1130,700); F.heb(t+2.1,e+.5,'zerlegt',4,.45)
# ---- 3 Fundstellen
t=e+1.6; F.kapitel(t,'Fundstellen'); B.klicke(t-.5,'text',.5); F.kamera(t-.4,1.0,*LISTE); e=F.sprich(t,'s30'); B.klicke(t+.6,'pdf',.7); weg(t+1.1,560,700)
t=max(e,t+1.9)+.6; e=F.sprich(t,'s31'); F.klick(t+.4,'suche',.6); z=F.reihe(t+.8,'tippen',10); weg(t+.9,560,700,.4); F.taste(z+.1,z+1.0,'Eingabe'); F.platte(z+.5,'gefunden',fade=.3); F.heb(z+.8,max(e,z+1.6)+.5,'treffer',4,.4)
t=max(e,z+1.6)+.9; F.kamera(t-.3,1.0,*TEXT); e=F.sprich(t,'s32'); B.klicke(t+.4,'markup',.7); B.klicke(t+1.9,'weiter1',.6,.15); B.klicke(t+2.6,'weiter2',.2,.15); B.klicke(t+3.3,'weiter3',.2,.15); weg(t+3.8,1090,700)
t=max(e,t+4.1)+.6; e=F.sprich(t,'s33'); B.klicke(t+.4,'snippet',.7); weg(t+.9); F.heb(t+1.6,e+.4,'auszug',4,.45)
# ---- 4 Prüfen
t=e+.9; F.kapitel(t,'Prüfen'); F.kamera(t-.3,1.0,*RECHTS); e=F.sprich(t,'s40',x=760); F.heb(t+.4,t+2.1,'steckbrief',4,.45); F.heb(t+2.4,e+.4,'befehl',4,.45)
t=e+.8; F.platte(t-.2,'alle',fade=.35); F.kamera(t-.3,1.0,*LISTE); e=F.sprich(t,'s41',x=1300); B.waehle('probleme',t+.8,t+1.5,t+2.2); weg(t+2.6,900,690); F.heb(t+3.0,e+.7,[253,770,354,26],4,.45)
p1=e+1.4; F.kamera(p1-.6,.8,*GANZ)
ABSPANN=B.ende(p1,[(('Tokens',),'die Wörter im Index'),(('Markup',),'alle Fundstellen im Text'),(('Nur Probleme',),'was fehlt oder Fehler hat')],'E05  ·  Preferences')
BESCHREIBUNG=dict(titel='Dokumente',staffel='2 - Arbeiten',stand='CTX Studio Deluxe 1.0',erstellt='2026-12-24',
 schlagworte=['Oracle Text','CTX_DOC','Dokumente','Word','PDF','AUTO_FILTER','FILTER','TOKENS','MARKUP','HIGHLIGHT','SNIPPET','Komposita','Status','Live-SQL'],
 kurz=['Das Video öffnet im Modul „Dokumente“ von CTX Studio eine Word- und eine PDF-Datei, zeigt den Text, den','Oracle Text daraus liest, die Wörter im Index und die Fundstellen einer Suche.'],
 schritte=['Links „Dokumente“ wählen und oben den Index einstellen, hier DOKUMENT_IX. Darunter stehen seine Dateien mit ihrem Status.','Eine Datei anklicken: Der Reiter „Text“ zeigt, was Oracle Text liest. „HTML“ zeigt es mit Überschrift und Absätzen.','Der Reiter „Tokens“ zeigt die Wörter im Index. Zusammengesetzte Wörter stehen ganz und in Teilen darin: HAFENORDNUNG, HAFEN, ORDNUNG.','Oben ein Suchwort eintippen und die Eingabetaste drücken. Mit „Liste filtern“ bleiben nur die Treffer stehen.','„Markup“ hebt die Fundstellen hervor; die Pfeile springen von einer zur nächsten.','„Snippet“ schneidet kurze Stücke rund um die Treffer heraus.','Rechts stehen der Steckbrief des Index und der fertige Befehl; „Kopieren“ legt ihn in die Zwischenablage.','„Nur Probleme“ zeigt Dateien, die ausstehen, fehlen oder Fehler haben.'],
 tasten=[('Eingabe','im Suchfeld: suchen')],
 siehe=['E02 Suchen im Query-Labor','E05 Preferences','E07 Index pflegen'],
 nachweise=SCHLUSS)
if __name__=='__main__': B.zeig(p1)
