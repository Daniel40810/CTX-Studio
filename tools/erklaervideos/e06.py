"""E06 „Thesaurus“ – das Drehbuch."""
from helfer import *
B=Buch('e06'); F=B.F
t0=B.anfang('E06','Thesaurus','Begriffe  ·  Netz  ·  Expansion  ·  Query-Labor  ·  Ergänzen')
F.platte(0,'start'); F.mz=[(-2,-1,(900,600))]
LINKS=(600,480,1.4); KARTE=(820,480,1.4); UNTEN=(850,610,1.5)
def weg(t,x=1120,y=690,d=.5): F.mz.append((t,t+d,(x,y)))
# ---- 1 Begriffe
t=t0-.1; F.kapitel(t0,'Begriffe'); e=F.sprich(t,'s10',x=1300); F.kamera(t,1.0,*LINKS); F.heb(t+1.7,e+.4,[270,372,118,174],3,.45)
t=e+.6; e=F.sprich(t,'s11'); F.kamera(t-.1,1.0,*KARTE); B.klicke(t+.4,'netz',.7); B.klicke(t+1.5,'ganz',.7,.5); weg(t+2.1,1130,760)
# ---- 2 Mehr finden
t=e+.9; F.kapitel(t,'Mehr finden'); e=F.sprich(t,'s20'); B.klicke(t+.4,'expansion',.6); B.waehle('operator',t+1.3,t+1.8,t+2.3,.2); B.waehle('ebene',t+2.9,t+3.4,t+3.9,.2); B.klicke(t+4.7,'expandieren',.6); weg(t+5.2,1120,640); F.heb(t+5.4,t+6.9,'woerter',4,.45)
t=max(e,t+6.9)+.4; F.kamera(t-.2,1.0,*UNTEN); e=F.sprich(t,'s21',oben=True); B.waehle('index',t+.7,t+1.3,t+1.9,.2); B.klicke(t+2.7,'zaehlen',.6); weg(t+3.2,1120,690); F.heb(t+3.4,e+.8,[560,764,592,32],4,.5)
t=e+1.2; F.kamera(t-.3,.9,*GANZ); e=F.sprich(t,'s22',x=520); B.klicke(t+.6,'labor',.8,.35); weg(t+1.2,900,720); F.heb(t+1.3,t+2.3,[287,274,330,30],4,.45); F.kamera(t+1.9,1.0,1010,610,1.45); F.heb(t+2.8,e+.5,'dokument',4,.4)
# ---- 3 Ergänzen
t=e+1.1; F.kapitel(t,'Ergänzen'); F.platte(t-.3,'karte',fade=.45); F.kamera(t-.4,1.0,800,500,1.3); e=F.sprich(t,'s30'); B.klicke(t+1.0,'beziehung',.8); B.waehle('art',t+2.1,t+2.7,t+3.3,.2); F.klick(t+4.0,'begriff',.4); z=F.reihe(t+4.2,'tippen',9); B.klicke(z+.7,'dazu',.6); weg(z+1.2,1000,690)
t=max(e,z+.7)+.5; F.kamera(t-.2,1.0,980,450,1.25); e=F.sprich(t,'s31'); F.heb(t+.4,t+1.5,'befehl',4,.45); F.platte(t+1.6,'netz_neu',fade=.35); B.klicke(t+2.6,'speichern',.7); weg(t+3.1,1130,760); F.kamera(t+3.0,1.0,*KARTE)
p1=max(e,t+3.2)+2.0; F.kamera(p1-.6,.8,*GANZ)
ABSPANN=B.ende(p1,[(('NT',),'findet auch alle Unterbegriffe'),(('SYN',),'findet gleichbedeutende Wörter'),(('Treffer zählen',),'zeigt, was es bringt')],'E07  ·  Index pflegen')
BESCHREIBUNG=dict(titel='Thesaurus',staffel='2 - Arbeiten',stand='CTX Studio Deluxe 1.0',erstellt='2026-12-24',
 schlagworte=['Oracle Text','CTX_THES','Thesaurus','Oberbegriff','Unterbegriff','Synonym','BT','NT','RT','SYN','Expansion','COUNT_HITS','Netz','CREATE_RELATION'],
 kurz=['Das Video zeigt im Modul „Thesaurus“ von CTX Studio die Begriffe rund um die Küste, sucht mit ihnen nach','allen Arten von Schiffen auf einmal und ergänzt ein neues Wort.'],
 schritte=['Links „Thesaurus“ wählen. Der Baum ordnet die Begriffe vom Oberbegriff zum Unterbegriff.','Der Reiter „Netz“ zeigt die Beziehungen als Bild, mit „Ganzer Thesaurus“ alle auf einmal: grün Ober- und Unterbegriffe, gelb Synonyme, rot gestrichelt verwandte Begriffe.','Im Reiter „Expansion“ den Operator NT und zwei Ebenen wählen und „Expandieren“ anklicken: So sieht man, welche Wörter Oracle Text einsetzt.','Unten einen Index wählen und „Treffer zählen“ anklicken: Das Wort allein und der Operator stehen im Vergleich.','„Im Query-Labor“ übergibt die Suche, hier NT(schiff, 2, KUESTE).','Im Reiter „Begriffskarte“ mit „Beziehung …“ einen Unterbegriff ergänzen, hier BARKASSE. Ein unbekanntes Wort wird dabei angelegt.','Änderungen sammeln sich rechts als Befehl. Erst „Speichern“ führt sie aus, „Verwerfen“ nimmt sie zurück.'],
 tasten=[('Enter','in Fenstern: bestätigen'),('Doppelklick','auf einen Begriff im Netz: dorthin springen')],
 siehe=['E02 Suchen im Query-Labor','E05 Preferences','E07 Index pflegen'],
 nachweise=SCHLUSS[:2]+['Der Begriff BARKASSE wurde für das Video nicht wirklich gespeichert.']+SCHLUSS[2:])
if __name__=='__main__': B.zeig(p1)
