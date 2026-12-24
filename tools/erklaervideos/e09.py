"""E09 „Textanalyse“ – das Drehbuch."""
from helfer import *
B=Buch('e09'); F=B.F
t0=B.anfang('E09','Textanalyse','Entitäten  ·  Eigene Regeln  ·  Stimmung  ·  Thema  ·  Auswertung')
F.platte(0,'start'); F.mz=[(-2,-1,(900,600))]
LINKS=(640,440,1.35); MITTE=(850,490,1.42); TEXT=(850,520,1.45)
def weg(t,x=1150,y=600,d=.5): F.mz.append((t,t+d,(x,y)))
# ---- 1 Entitäten
t=t0-.1; F.kapitel(t0,'Entitäten'); e=F.sprich(t,'s10',x=900); F.kamera(t,1.0,*LINKS); F.heb(t+.4,t+1.5,'liste',4,.45); B.klicke(t+2.2,'englisch',.7)
t=e+.5; F.kamera(t-.3,1.0,*MITTE); e=F.sprich(t,'s11'); B.klicke(t+.2,'test',.6); F.klick(t+1.1,'textfeld',.5); z=F.reihe(t+1.3,'tippen_en',14); B.klicke(z+.6,'extrahieren_en',.6); weg(z+1.1,1140,590)
t=max(e,z+1.0)+.3; F.kamera(t-.5,1.0,*TEXT); e=F.sprich(t,'s12',oben=True); F.heb(t+.3,t+3.0,[512,466,670,60],4,.4); F.heb(t+3.3,e+.4,'extrahieren_en_liste',4,.4)
# ---- 2 Eigene Regeln
t=e+1.2; F.kapitel(t,'Eigene Regeln'); F.kamera(t-.4,1.0,*LINKS); e=F.sprich(t,'s20',x=900); B.klicke(t+.5,'eigene',.7); weg(t+1.0,1150,650); F.kamera(t+.9,1.0,*MITTE); F.heb(t+2.0,e+.3,'regelliste',4,.4)
t=e+.6; B.klicke(t,'zurueck',.6); F.klick(t+.8,'textfeld',.5); z=F.reihe(t+1.0,'tippen_de',14); B.klicke(z+.5,'extrahieren_de',.6); weg(z+1.0,1140,600)
t=z+.4; F.kamera(t-.3,1.0,*TEXT); e=F.sprich(t,'s21',oben=True); F.heb(t+1.0,t+3.2,[512,466,670,70],4,.4); F.heb(t+3.4,e+.5,'extrahieren_de_liste',4,.4)
# ---- 3 Stimmung
t=e+1.2; F.kapitel(t,'Stimmung'); F.kamera(t-.4,1.0,*LINKS); e=F.sprich(t,'s30',x=900); B.klicke(t+.6,'stimmung',.7); F.kamera(t+1.0,1.0,*MITTE); B.klicke(max(t+2.6,e-.8),'bewerten',.7,.35); g=max(t+2.6,e-.8); weg(g+.5,1150,390)
t=max(e,g+.7)+.4; e=F.sprich(t,'s31'); F.kamera(t-.4,.9,850,490,1.7); F.heb(t+.1,e+.5,[514,401,238,12],4,.4)
t=e+.8; e=F.sprich(t,'s32'); F.klick(t+.5,'thema',.5); z=F.reihe(t+.7,'thema_tippen',6); B.klicke(max(z+.5,e-1.0),'bewerten_thema',.6,.35); g=max(z+.5,e-1.0); weg(g+.5,1150,390); F.heb(g+.9,g+2.8,[514,401,238,12],4,.4)
# ---- 4 Auswertung
t=max(e,g+3.0)+.6; F.kapitel(t,'Auswertung'); B.klicke(t-.2,'auswertung',.6); e=F.sprich(t,'s40'); F.kamera(t-.4,1.0,*MITTE); B.klicke(max(t+1.6,e-1.4),'auswerten',.7,.4); g=max(t+1.6,e-1.4); weg(g+.5,1165,440)
t=max(e,g+.8)+.4; F.kamera(t-.8,1.0,850,560,1.5); e=F.sprich(t,'s41',oben=True); F.heb(t+.1,t+1.5,[512,486,163,58],4,.4); F.heb(t+1.8,e+1.6,'verteilung',4,.4)
p1=e+2.3; F.kamera(p1-.6,.8,*GANZ)
ABSPANN=B.ende(p1,[(('Extrahieren',),'findet Namen, Orte und Zahlen'),(('Thema',),'fragt nach einem Stichwort'),(('Auswertung',),'vergleicht mit deinen Noten')],'E10  ·  SQL-Konsole')
BESCHREIBUNG=dict(titel='Textanalyse',staffel='3 - Vertiefen',stand='CTX Studio Deluxe 1.0',erstellt='2026-12-24',
 schlagworte=['Oracle Text','CTX_ENTITY','EXTRACT','Entitäten','Policy','AUTO_LEXER','Sentiment','SENTIMENT_AGGREGATE','Stimmung','Thema','Auswertung','SA_TRAIN_MODEL'],
 kurz=['Das Video zeigt im Modul „Textanalyse“ von CTX Studio, wie Oracle Text Namen, Orte und Zahlen aus Sätzen holt,','mit eigenen und mitgelieferten Regeln, und wie es die Stimmung von 40 Bewertungen misst.'],
 schritte=['Links „Textanalyse“ wählen. Oben stehen die Extraktions-Policies, darunter die Klassifizierer für die Stimmung.','CD_ENTITAETEN_EN anklicken: Diese Policy nutzt die Regeln und das Wörterbuch von Oracle, beides gibt es nur für Englisch.','Im Reiter „Test“ einen Satz eingeben und „Extrahieren“ anklicken. Die Treffer stehen farbig im Text und darunter als Tabelle mit Herkunft.','CD_ENTITAETEN_DE anklicken: Der Reiter „Regeln“ zeigt eigene Muster. „Muster“ fügt fertige Beispiele ein, „Speichern“ prüft und übersetzt die Regeln.','Eigene Regeln schreibt man ohne Umlaute, in Umschrift: „weis“ statt „weiß“, „Fahre“ statt „Fähre“.','Unter „Sentiment“ den Standard-Klassifizierer wählen, im Reiter „Test“ die Quelle CTXS_PRUEF_SA_IX, und „Bewerten“ anklicken. Er braucht einen Index mit AUTO_LEXER.','Die Werte reichen von -100 bis +100. „neutral“ legt fest, wie weit um 0 herum ein Text als neutral gilt.','Ein Stichwort bei „Thema“, hier staff für das Personal, bewertet nur, was der Text darüber sagt.','Im Reiter „Auswertung“ vergleicht „Auswerten“ die Werte mit den eigenen Noten aus der Label-Tabelle. Einen eigenen Klassifizierer trainiert der Reiter „Training“.'],
 tasten=[('Enter','in Fenstern: bestätigen'),('Doppelklick','auf eine Bewertung: im Modul Dokumente öffnen')],
 siehe=['E05 Preferences','E08 Klassifikation','E10 SQL-Konsole'],
 nachweise=SCHLUSS[:2]+['Die 40 Bewertungen sind erfundene Testtexte aus der Tabelle CTXS_PRUEF_SA. Ausgewertet sind die 34, die als positiv','oder negativ benotet sind: 32 richtig, die beiden anderen hält der Standard-Klassifizierer für neutral.']+SCHLUSS[2:])
if __name__=='__main__': B.zeig(p1)
