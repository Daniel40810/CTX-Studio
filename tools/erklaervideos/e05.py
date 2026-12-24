"""E05 „Preferences“ – das Drehbuch."""
from helfer import *
B=Buch('e05'); F=B.F
t0=B.anfang('E05','Preferences','Katalog  ·  Lexer  ·  Test-Werkbank  ·  Kopie  ·  Vorlage')
F.platte(0,'start'); F.mz=[(-2,-1,(900,600))]
LINKS=(620,470,1.4); MITTE=(850,460,1.45); WERK=(850,470,1.5); BREIT=(900,440,1.22)
def weg(t,x=1130,y=770,d=.5): F.mz.append((t,t+d,(x,y)))
# ---- 1 Katalog
t=t0-.1; F.kapitel(t0,'Katalog'); e=F.sprich(t,'s10',x=1300); F.kamera(t,1.0,*LINKS); F.heb(t+.9,e+.3,'katalog',4,.45)
t=e+.6; e=F.sprich(t,'s11'); B.klicke(t+.5,'lexer',.7); F.kamera(t+.9,1.0,*MITTE); B.klicke(t+2.6,'gesetzt',.8); weg(t+3.1,1130,740)
# ---- 2 Testen
t=e+.9; F.kapitel(t,'Testen'); e=F.sprich(t,'s20'); B.klicke(t+.4,'werkbank',.6); F.kamera(t+.5,.9,*WERK); B.waehle('stoppliste',t+1.4,t+2.0,t+2.6,.25); F.klick(t+3.1,'satz',.4); z=F.reihe(t+3.3,'tippen',30); weg(t+3.5,1130,680); B.klicke(z+.6,'zerlegen',.5); weg(z+1.1,1130,740)
t=z+1.0; e=F.sprich(t,'s21'); F.heb(t+.5,e+.5,'kutter',4,.45)
# ---- 3 Ändern
t=e+1.6; F.kapitel(t,'Kopieren und ändern'); B.klicke(t-.5,'zurueck',.5); F.kamera(t-.4,1.0,*BREIT); e=F.sprich(t,'s30'); B.klicke(t+.8,'kopieren',.8); B.klicke(t+2.5,'kopie',.7); weg(t+3.0,1160,760)
t=max(e,t+3.0)+.6; e=F.sprich(t,'s31',oben=True); B.waehle('gross',t+.7,t+1.5,t+2.2); weg(t+2.6,1160,760); F.kamera(t+2.5,1.0,1010,470,1.35); F.heb(t+3.1,e+.4,'befehl',4,.4)
t=e+.7; F.kamera(t-.3,1.0,*BREIT); e=F.sprich(t,'s32'); B.klicke(t+.6,'speichern',.8); weg(t+1.1,1160,760); F.heb(t+1.3,t+2.3,'neu_im_katalog',4,.45); F.heb(t+2.6,e+.4,[530,291,568,26],4,.45)
# ---- 4 Vorlage
t=e+1.0; F.kapitel(t,'Vorlage'); F.platte(t-.3,'vorlagen',fade=.4); F.kamera(t-.3,1.0,740,480,1.3); e=F.sprich(t,'s40'); B.klicke(t+.8,'vorlage',.8); B.klicke(t+3.2,'anwenden',.8); weg(t+3.7,1010,420)
t=max(e,t+4.1)+.3; F.kamera(t-.5,.9,768,430,1.3); F.klick(t,'praefix',.4); z=F.reihe(t+.3,'praefix_tippen',7); B.klicke(z+.9,'anlegen',.8); F.platte(z+1.5,'wizard',fade=.2)
t=z+.8; e=F.sprich(t,'s41'); F.kamera(t+.4,1.0,768,432,1.25); weg(t+1.0,980,560); F.heb(t+1.7,e+.8,'vorgewaehlt',4,.45)
p1=e+1.5; F.kamera(p1-.6,.8,*GANZ)
ABSPANN=B.ende(p1,[(('Test-Werkbank',),'zeigt, wie ein Satz zerlegt wird'),(('Kopieren',),'erst eine Kopie, dann ändern'),(('Vorlage',),'alle Bausteine auf einmal')],'E06  ·  Thesaurus')
BESCHREIBUNG=dict(titel='Preferences',staffel='2 - Arbeiten',stand='CTX Studio Deluxe 1.0',erstellt='2026-12-24',
 schlagworte=['Oracle Text','CTX_DDL','Preferences','Lexer','BASIC_LEXER','COMPOSITE','MIXED_CASE','Wordlist','Stoplist','Test-Werkbank','POLICY_TOKENS','Vorlage','Live-DDL'],
 kurz=['Das Video zeigt im Modul „Preferences“ von CTX Studio die Bausteine, mit denen Oracle Text Texte liest:','einen deutschen Lexer ansehen, testen, kopieren und ändern und alles zusammen aus einer Vorlage anlegen.'],
 schritte=['Links „Preferences“ wählen. Der Katalog ordnet die Bausteine nach Aufgabe; die Vorgaben von CTXSYS sind schreibgeschützt.','Einen Baustein anklicken, hier CD_LEXER_DE. „nur gesetzte“ blendet alles aus, was auf Standard steht.','Im Reiter „Test-Werkbank“ Lexer und Stoppliste wählen, einen Satz eintippen und „Zerlegen“ anklicken. Rechts stehen die Wörter, die im Index landen.','Zurück im „Editor“ auf „Kopieren“ klicken und einen Namen eingeben.','Ein Attribut ändern, hier MIXED_CASE auf TRUE: Groß- und Kleinschreibung zählt dann. Rechts steht der passende Befehl.','„Speichern“ legt die Kopie an. Vorhandene Indizes übernehmen Änderungen erst nach einem Rebuild oder wenn sie neu angelegt werden.','Schneller: im Katalog unter „Vorlagen“ eine Vorlage wählen, „Anwenden“ anklicken und ein Präfix für die Namen eingeben.','„Anlegen“ legt alle Bausteine an und öffnet auf Wunsch den Assistenten für einen neuen Index; Lexer, Wortliste und Stoppliste sind dort schon gewählt.'],
 tasten=[('Enter','in Fenstern: bestätigen'),('Esc','Fenster schließen, ohne etwas anzulegen')],
 siehe=['E03 Index anlegen','E04 Dokumente','E07 Index pflegen'],
 nachweise=SCHLUSS[:2]+['Die Wörter in der Test-Werkbank sind die aufgezeichneten Tokens derselben Meldung aus MELDUNG_IX (gleicher','Lexer, gleiche Stoppliste). Die Kopie und die Bausteine mit HAFEN_ wurden für das Video nicht wirklich angelegt.']+SCHLUSS[2:])
if __name__=='__main__': B.zeig(p1)
