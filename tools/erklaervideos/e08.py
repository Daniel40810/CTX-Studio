"""E08 „Klassifikation“ – das Drehbuch."""
from helfer import *
B=Buch('e08'); F=B.F
t0=B.anfang('E08','Klassifikation','Regeln  ·  Zuordnen  ·  Auswerten  ·  Gruppen  ·  Training')
F.platte(0,'start'); F.mz=[(-2,-1,(900,600))]
LINKS=(640,440,1.35); MITTE=(850,480,1.42); UNTEN=(850,560,1.5); BREIT=(800,460,1.25)
def weg(t,x=1190,y=780,d=.5): F.mz.append((t,t+d,(x,y)))
# ---- 1 Regeln
t=t0-.1; F.kapitel(t0,'Regeln'); e=F.sprich(t,'s10',x=900); F.kamera(t,1.0,*LINKS); F.heb(t+.5,t+1.6,'liste',4,.45); B.klicke(t+1.9,'regeln',.7); weg(t+2.4,1150,770); F.kamera(t+2.3,1.0,*MITTE); F.heb(t+3.3,e+.3,[512,338,670,276],4,.4)
# ---- 2 Zuordnen
t=e+1.0; F.kapitel(t,'Zuordnen'); e=F.sprich(t,'s20'); B.klicke(t-.4,'matches',.6); F.platte(t+.1,'quelle',fade=.3); F.klick(t+.7,'textfeld',.5); z=F.reihe(t+.9,'tippen',12); B.klicke(z+.6,'pruefen',.6); weg(z+1.1,1150,790); F.heb(max(z+1.0,t),max(e,z+2.2)+.2,'ergebnis',4,.4)
t=max(e,z+2.2)+.5; F.kamera(t-.3,1.0,*UNTEN); e=F.sprich(t,'s21',oben=True); F.heb(t+.7,t+2.2,'wort',4,.45); F.heb(t+2.5,e+.5,'regel',4,.45)
# ---- 3 Auswerten
t=e+1.2; F.kapitel(t,'Auswerten'); B.klicke(t-.3,'auswertung',.6); F.kamera(t-.4,1.0,*MITTE); e=F.sprich(t,'s30'); F.platte(t+.3,'vorbereitet',fade=.3); F.klick(t+1.1,'filter',.5); z=F.reihe(t+1.3,'filter_tippen',12); F.platte(z+.1,'bereit',fade=.3); B.klicke(max(z+.9,e-.7),'auswerten',.6,.35); g=max(z+.9,e-.7); weg(g+.5,1150,780)
t=max(e,g+.6)+.5; e=F.sprich(t,'s31',oben=True); F.heb(t+.1,t+1.5,[512,346,163,58],4,.45); F.heb(t+1.8,e+.6,[905,478,40,292],4,.4)
# ---- 4 Der zweite Klassifikator
t=e+1.3; F.kapitel(t,'Zwei im Vergleich'); B.klicke(t-.2,'svm',.7); F.kamera(t-.3,1.0,*BREIT); e=F.sprich(t,'s40',x=950); B.klicke(e-.5,'auswerten_svm',.7,.35); weg(e,1150,780)
t=e+.4; F.kamera(t-.4,1.0,*MITTE); e=F.sprich(t,'s41',oben=True); F.heb(t+.8,e+.6,[636,492,272,276],4,.4)
# ---- 5 Gruppen
t=e+1.3; F.kapitel(t,'Gruppen'); B.klicke(t-.2,'gruppen',.7,.45); weg(t+.4,1000,360); F.kamera(t-.3,1.0,*MITTE); e=F.sprich(t,'s50',oben=True); F.heb(t+1.2,e+.2,'karte',4,.4)
t=e+.7; F.kamera(t-.3,1.0,850,570,1.6); e=F.sprich(t,'s51',oben=True); B.klicke(t+.7,'kreis',.7,.3); F.heb(t+2.0,e+.6,'meldungen',4,.4)
# ---- 6 Training
t=e+1.3; F.kapitel(t,'Training'); B.klicke(t-.1,'training',.7); weg(t+.5,1150,560); F.kamera(t-.3,1.0,820,430,1.42); e=F.sprich(t,'s60'); F.heb(t+1.2,e+.4,[508,242,678,140],4,.4)
p1=e+1.3; F.kamera(p1-.6,.8,*GANZ)
ABSPANN=B.ende(p1,[(('MATCHES',),'zeigt, welche Regel greift'),(('Auswertung',),'misst mit Texten, die er nicht kennt'),(('Clustering',),'findet Gruppen ohne Vorgabe')],'E09  ·  Textanalyse')
BESCHREIBUNG=dict(titel='Klassifikation',staffel='3 - Vertiefen',stand='CTX Studio Deluxe 1.0',erstellt='2026-12-24',
 schlagworte=['Oracle Text','CTXRULE','MATCHES','MATCH_SCORE','CTX_CLS','RULE_CLASSIFIER','SVM_CLASSIFIER','Clustering','KMEAN','Verwechslungsmatrix','Training','Holdout'],
 kurz=['Das Video zeigt im Modul „Klassifikation“ von CTX Studio, wie Texte ihre Kategorie finden: mit Regeln und','mit einem SVM-Klassifikator, gemessen an 24 Meldungen, die beide nicht kennen, und als Gruppen ohne Vorgabe.'],
 schritte=['Links „Klassifikation“ wählen und einen Klassifikator anklicken. Der Reiter „Regeln“ zeigt seine Regeln; „Namen“ legt fest, aus welcher Tabelle die Kategorien ihre Namen bekommen.','Im Reiter „MATCHES“ als Quelle MELDUNG_IX wählen, einen Text eingeben und „Prüfen“ anklicken.','Oben steht die beste Kategorie, darunter jede Regel, die greift, und ganz unten das Wort, das sie ausgelöst hat.','Im Reiter „Auswertung“ Quelle und Soll-Spalte wählen, dazu einen Filter wie d.TEIL = \'TEST\', und „Auswerten“ anklicken. So zählen nur Meldungen, die nicht zum Training gehörten.','Die Verwechslungsmatrix zeigt je Zeile, wo die Meldungen einer Kategorie gelandet sind; „keine“ heißt: keine Regel griff.','Dasselbe mit dem SVM-Klassifikator wiederholen und vergleichen.','Links unter „Cluster-Ergebnisse“ ein gespeichertes Ergebnis öffnen und einen Kreis anklicken: Rechts stehen seine Begriffe und Meldungen.','Im Reiter „Training“ entsteht aus Meldungen mit bekannter Kategorie ein eigener Klassifikator; „Holdout“ hält einen Teil für die Auswertung zurück.'],
 tasten=[('Enter','im Feld Filter: auswerten'),('Doppelklick','auf eine Meldung: im Modul Dokumente öffnen')],
 siehe=['E02 Suchen im Query-Labor','E07 Index pflegen','E09 Textanalyse'],
 nachweise=SCHLUSS[:2]+['Die Beispiele zum Trainieren stehen in MELDUNG_KATEGORIE (144 Meldungen, TEIL = \'TRAIN\'), gemessen wird an den','24 übrigen (TEIL = \'TEST\'): Regeln 9 von 24, SVM 24 von 24. Trainiert und geclustert wird im Video nicht.']+SCHLUSS[2:])
if __name__=='__main__': B.zeig(p1)
