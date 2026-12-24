"""E07 „Index pflegen“ – das Drehbuch."""
from helfer import *
B=Buch('e07'); F=B.F
t0=B.anfang('E07','Index pflegen','Dashboard  ·  Fehler  ·  Fragmentierung  ·  Optimieren  ·  Jobs')
F.platte(0,'start'); F.mz=[(-2,-1,(900,600))]
OBEN=(860,440,1.2); TAFEL=(860,600,1.25); FENSTER=(768,440,1.35); RECHTS=(1130,480,1.35)
def weg(t,x=1180,y=780,d=.5): F.mz.append((t,t+d,(x,y)))
# ---- 1 Überblick
t=t0-.1; F.kapitel(t0,'Überblick'); e=F.sprich(t,'s10'); F.kamera(t,1.0,*OBEN); d=(e-t-1.8)/3; [F.heb(t+1.8+i*d,t+1.8+i*d+d-.1,n,4,.4) for i,n in enumerate(('groesse','pflege','fehler'))]
t=e+.7; F.platte(t-.3,'tabelle',fade=.45); F.kamera(t-.3,1.0,*TAFEL); e=F.sprich(t,'s11',oben=True); F.heb(t+.9,t+2.1,[252,605,36,130],4,.45); F.heb(t+2.3,e+.4,'rot',4,.45)
# ---- 2 Fehler
t=e+1.0; F.kapitel(t,'Fehler'); F.platte(t-.4,'zu',fade=.45); F.kamera(t-.4,1.0,*OBEN); e=F.sprich(t,'s20'); B.klicke(t+.9,'saeule',.8); weg(t+1.4,1150,560); F.kamera(t+1.3,1.0,*FENSTER); F.heb(t+2.6,e+.4,'fehlerzeilen',4,.45)
# ---- 3 Optimieren
t=e+1.5; F.kapitel(t,'Optimieren'); B.klicke(t-.5,'zu',.7); F.kamera(t-.4,1.0,*OBEN); e=F.sprich(t,'s30'); F.klick(t+.9,'index_zeile',.7); F.klick(t+1.12); F.platte(t+1.25,'index',fade=.35); weg(t+1.7,1180,760); F.heb(t+2.5,e+.5,'fragmentierung',4,.45)
t=e+.9; F.platte(t-.3,'index_unten',fade=.45); F.kamera(t-.3,1.0,700,560,1.25); e=F.sprich(t,'s31',oben=True); B.klicke(t+1.2,'optimieren',.8,.35); F.kamera(t+1.6,1.0,*FENSTER); B.klicke(t+3.7,'ausfuehren',.8); weg(t+4.2,1000,700); F.kamera(t+4.0,1.0,*GANZ)
# ---- 4 Planen
t=max(e,t+4.6)+.8; F.kapitel(t,'Planen'); e=F.sprich(t,'s40'); B.klicke(t+.7,'planen',.7); F.kamera(t+1.0,1.0,*FENSTER); B.waehle('aktion',t+1.9,t+2.4,t+2.9,.2); B.waehle('zeitplan',t+3.5,t+4.1,t+4.6,.2); B.klicke(max(e,t+5.1)+.6,'anlegen',.7,.35); g=max(e,t+5.1)+1.1; weg(g,1250,560)
t=g+.1; F.kamera(t-.2,1.0,*RECHTS); e=F.sprich(t,'s41',x=370); F.heb(t+.5,t+1.7,'job',4,.45); F.heb(t+2.0,e+.6,[980,720,408,68],4,.45)
p1=e+1.4; F.kamera(p1-.6,.8,*GANZ)
ABSPANN=B.ende(p1,[(('Ampel',),'Rot: Fehler, Gelb: Pflege'),(('Optimieren',),'macht den Index wieder kompakt'),(('Planen',),'erledigt es von selbst')],'E08  ·  Klassifikation')
BESCHREIBUNG=dict(titel='Index pflegen',staffel='2 - Arbeiten',stand='CTX Studio Deluxe 1.0',erstellt='2026-12-24',
 schlagworte=['Oracle Text','Dashboard','Index-Manager','Pflege','Fragmentierung','Garbage','INDEX_STATS','CTX_USER_INDEX_ERRORS','OPTIMIZE_INDEX','FULL','DBMS_SCHEDULER','Wartungsjob'],
 kurz=['Das Video zeigt im Dashboard von CTX Studio, welcher Index Pflege braucht, liest die Fehler eines Tages,','optimiert einen zerstückelten Index und plant das für jeden Sonntag.'],
 schritte=['Links „Dashboard“ wählen: oben die Kennzahlen, darunter Größe, Pflegezustand und Fehler je Tag.','In der Tabelle auf die Ampel achten: Rot steht für Fehler der letzten 7 Tage, Gelb für ausstehende Änderungen, Garbage ab 10 % oder Fragmentierung ab 20 %.','Bei „Fehler je Tag“ eine Säule anklicken: Die Liste zeigt Index, Textkey und Meldung.','Einen Index in der Tabelle doppelt anklicken: Der Reiter „Index“ zeigt Fragmentierung, Garbage und die häufigsten Wörter.','Unten bei „Fragmentierung“ auf „Optimieren …“ klicken, die Stufe FULL lassen und mit „Optimieren“ starten.','Im „Index-Manager“ auf „Planen“ klicken, die Aktion OPTIMIZE_FULL und den Zeitplan „Sonntags 03:00“ wählen und „Job anlegen“ anklicken. Dafür braucht der Benutzer das Recht CREATE JOB.','Der Job steht danach im Reiter „Jobs“; dort lässt er sich sofort ausführen, abschalten und löschen.'],
 tasten=[('Enter','in Fenstern: bestätigen'),('Doppelklick','in der Tabelle: Index im Detail öffnen')],
 siehe=['E03 Index anlegen','E04 Dokumente','E10 SQL-Konsole'],
 nachweise=SCHLUSS[:2]+['Optimiert und geplant wurde für das Video nicht wirklich; der Job in der Liste ist nachgestellt.']+SCHLUSS[2:])
if __name__=='__main__': B.zeig(p1)
