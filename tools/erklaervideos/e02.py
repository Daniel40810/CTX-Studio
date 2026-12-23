"""E02 „Suchen im Query-Labor“ – das Drehbuch."""
from helfer import *
B=Buch('e02'); F=B.F
t0=B.anfang('E02','Suchen im Query-Labor','Index  ·  Suche  ·  Treffer  ·  Operatoren  ·  Explain')
F.platte(0,'leer'); F.mz=[(-2,-1,(900,600))]
LISTE=(620,400,1.5); TIPPEN=(660,340,1.95); KNOEPFE=(877,380,1.2); TREFFER=(610,640,1.6); TEXT=(1190,640,1.6)
# ---- 1 Suchen
t=t0-.1; F.kapitel(t0,'Suchen'); e=F.sprich(t,'s10',x=1390); F.kamera(t+.3,1.0,*LISTE); B.waehle('index',t+1.2,t+2.7,t+3.5)
t=max(e,t+3.9)+.5; e=F.sprich(t,'s11'); F.kamera(t-.3,1.1,*TIPPEN); F.klick(t+.5,'schreibstelle',.7); z=F.reihe(t+.8,'tippen',10); F.zeigersicht=[(F.zeigersicht[0][0],t+.9)]
t=max(e,z)+.4; e=F.sprich(t,'s12'); F.taste(t+.1,t+1.5,'Strg','Eingabe'); F.kamera(t+.9,1.0,*GANZ); F.platte(t+1.7,'gefunden',fade=.3)
# ---- 2 Treffer
t=max(e,t+2.2)+.8; F.kapitel(t,'Treffer'); e=F.sprich(t,'s20'); F.kamera(t-.1,1.1,*TREFFER); F.heb(t+1.9,e+.4,'score',4,.4)
t=e+.6; e=F.sprich(t,'s21'); F.zeigersicht.append((t-.1,t+3.4)); F.mz.append((t-.5,t-.2,(760,700))); B.klicke(t+.6,'zweiter',.6,.25); F.kamera(t+1.1,1.2,*TEXT)
# ---- 3 Operatoren
t=max(e,t+4.4)+.9; F.kapitel(t,'Operatoren'); e=F.sprich(t,'s30'); F.kamera(t-.2,1.1,*KNOEPFE); F.platte(t+.3,'geleert',fade=.3); F.heb(t+.9,t+2.3,'palette',4,.4); F.zeigersicht.append((t+2.2,t+4.4)); F.mz.append((t+1.9,t+2.3,(980,600))); B.klicke(t+3.2,'unscharf',.8,.15); F.kamera(t+3.6,1.0,*TIPPEN); z=F.reihe(t+4.3,'vertippt',8)
t=max(e,z)+.35; F.taste(t,t+1.2,'Strg','Eingabe'); F.kamera(t+.6,1.0,*GANZ); F.platte(t+1.3,'trotzdem',fade=.3); t+=1.3; e=F.sprich(t,'s31'); F.heb(t+.7,e+.5,'treffer',4,.35)
t=e+.8; e=F.sprich(t,'s32'); F.kamera(t-.2,1.0,*KNOEPFE); F.heb(t+.7,e+.3,'palette',4,.4)
# ---- 4 Prüfen
t=e+.8; F.kapitel(t,'Prüfen'); e=F.sprich(t,'s40'); F.platte(t-.1,'vor_explain',fade=.3); F.zeigersicht.append((t+.1,t+2.0)); F.mz.append((t-.1,t+.1,(1240,330))); F.klick(t+.9,'explain_knopf',.7); F.platte(t+1.0,'explain',fade=.35); F.kamera(t+1.5,1.1,*TEXT)
t=max(e,t+3.8)+.9; e=F.sprich(t,'s41'); F.kamera(t-.3,1.0,*GANZ); F.zeigersicht.append((t+.1,t+2.6)); F.mz.append((t-.1,t+.1,(1240,330))); F.klick(t+1.1,'zaehlen_knopf',.8); F.platte(t+1.2,'gezaehlt',fade=.3); i=F.orte['info']; F.kamera(t+1.7,1.0,590,700,2.1); F.heb(t+2.4,e+1.4,[i[0],i[1],330,i[3]],3,.45)
p1=max(e,t+3)+1.7; F.kamera(p1-.6,.8,*GANZ)
ABSPANN=B.ende(p1,[(('Strg','Eingabe'),'Suche ausführen'),(('?',),'verzeiht Tippfehler'),(('AND',),'beide Wörter müssen vorkommen')],'E03  ·  Index anlegen')
BESCHREIBUNG=dict(titel='Suchen im Query-Labor',staffel='1 - Einstieg',stand='CTX Studio Deluxe 1.0',erstellt='2026-12-24',
 schlagworte=['Oracle Text','CTXSYS','Query-Labor','Suche','CONTAINS','Score','Snippet','Markup','Operatoren','Fuzzy','Explain','COUNT_HITS'],
 kurz=['Das Video sucht im Query-Labor von CTX Studio nach Wörtern, zeigt die Treffer mit ihren Fundstellen,','verzeiht einen Tippfehler und lässt sich die Suche von Oracle erklären.'],
 schritte=['Links „Query-Labor“ wählen und oben den Index einstellen, hier ORT_DOSSIER_IX.','Die Suche eintippen: leuchtturm AND (insel OR hafen).','Mit Strg+Eingabe ausführen, oder mit „Ausführen“. Die besten Treffer stehen oben.','Einen Treffer anklicken: Rechts steht das Dokument, jede Fundstelle ist markiert.','Einen Knopf unter der Suche anklicken, um einen Operator einzusetzen. „?Fuzzy“ setzt ein Fragezeichen vor das Wort; dann findet Oracle Text auch ähnlich geschriebene Wörter.','„Explain“ zeigt die Suche als Baum, so wie Oracle Text sie ausführt.','„Treffer zählen“ nennt nur die Zahl der Treffer, ohne sie zu laden.'],
 tasten=[('Strg+Eingabe','Suche ausführen')],
 siehe=['E03 Index anlegen','E04 Dokumente','E06 Thesaurus'],
 nachweise=SCHLUSS)
if __name__=='__main__': B.zeig(p1)
