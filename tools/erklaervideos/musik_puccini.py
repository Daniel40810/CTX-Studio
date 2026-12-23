#!/usr/bin/env python3
"""Puccini, Turandot, „Nessun dorma“ (1926) – leise eingespielt für kleines Orchester. Für CTX_Studio.

Noten: nessun_dorma.noten, gesetzt nach Ricordi 1926 (Platte 120205); gemeinfrei: Puccini † 1924, Textdichter Adami † 1946, Simoni † 1952.
Klang: FluidSynth mit MuseScore_General (MIT). Aufruf: musik_puccini.py nessun_dorma.noten ziel.wav LÄNGE_IN_S

A = Einleitung, T = Thema im Tenor (Celli und Oboe), R = Wiederkehr mit leisem Chor und Schluss.
FORMEN sind Folgen daraus; genommen wird die, deren Tempo dem Andante sostenuto (58) am nächsten kommt."""
import mido,sys,re,random,subprocess
noten,ziel,T=sys.argv[1],sys.argv[2],float(sys.argv[3]); random.seed(1926)
STUFE=dict(C=0,D=2,E=4,F=5,G=7,A=9,B=11)
def ton(s):
    m=re.fullmatch(r'([A-G])([#b]?)(\d)',s); return STUFE[m[1]]+{'#':1,'b':-1,'':0}[m[2]]+12*(int(m[3])+1)
takte={}
for z in open(noten,encoding='utf-8'):
    z=z.split('  #')[0].strip() if not z.startswith('#') else ''
    if not z: continue
    if z[0]=='[': name,n=z[1:z.index(']')].split(); takte[name]=(float(n),{}); continue
    s,rest=z.split(':'); p=0; l=[]
    for w in rest.split():
        t,d=w.split('/'); d=float(d)
        if t!='r': l.append((p,d,[ton(x) for x in t.split('.')]))
        p+=d
    assert abs(p-takte[name][0])<1e-6,(name,s,p)
    takte[name][1][s]=l
R=lambda b,a,e:[f'{b}{i}' for i in range(a,e+1)]
FORMEN=[['A2']+R('T',1,7)+R('R',8,14),['A1','A2']+R('T',1,7)+R('R',8,14),['A1','A2']+R('T',1,8)+R('R',5,14),['A1','A2']+R('T',1,8)+R('R',1,14)]
NACHHALL=2.2
# Dehnung je Takt: am Ende der Phrasen breiter, wie es in den Noten steht (poco rit., poco allarg., rall.)
WEITE={'A2':1.06,'T7':1.12,'R7':1.12,'R9':1.10,'R13':1.10}
def schlaege(f): return sum(takte[b][0]*WEITE.get(b,1) for b in f[:-1])+2.2
def tempo(f): return schlaege(f)*60/(T-NACHHALL)
form=min(FORMEN,key=lambda f:abs(tempo(f)/58-1)); bpm=tempo(form)
print('Takte',len(form),'Tempo %.1f'%bpm)
if not 48<=bpm<=68: print('Achtung: Für diese Länge passt keine Form gut.')
# Kanal: (Programm, Lautstärke, Lage, Hall)
STIMMEN={0:(48,84,56,72),1:(46,80,40,76),2:(42,92,74,64),3:(48,58,66,82),4:(68,60,50,74),5:(60,46,36,80),6:(52,52,64,96),7:(43,74,80,56),8:(49,60,60,84)}
l=[]
def dazu(p,d,k,n,v): l.append((max(0,p+random.uniform(-.010,.010)),d,k,n,max(1,min(112,int(v+random.uniform(-3,3))))))
z=0
for b in form:
    n,st=takte[b]; w=WEITE.get(b,1); teil,nr=b[0],int(b[1:])
    voll=teil=='R' and nr>=10; chor=teil=='R' and nr<=7
    kraft={'A':0,'T':0,'R':4}[teil]+(12 if voll else 0)+({8:2,9:7}.get(nr,0) if teil=='R' else 0)
    for p,d,ns in st.get('gesang',[]):                  # die Stimme: Celli, darüber leise die Oboe
        for x in ns:
            dazu(z+p*w,d*w*1.02,2,x,(56 if teil=='A' else 72)+kraft*.5)
            if teil=='A' or teil=='T': dazu(z+p*w,d*w,4,x+12,44 if teil=='A' else 50)
            if voll or nr in(8,9) and teil=='R': dazu(z+p*w,d*w,5,x,50+kraft)
    for p,d,ns in st.get('melodie',[]):
        for x in ns:
            dazu(z+p*w,d*w*1.02,0,x,66+kraft-(14 if x>=84 else 0))
            if chor and x<=79: dazu(z+p*w,d*w*1.03,6,x-(12 if x>76 else 0),50)
            if voll and x<84: dazu(z+p*w,d*w,5,x-12,46); dazu(z+p*w,d*w*1.02,2,x-12,58)
    for p,d,ns in st.get('gegen',[]):
        for x in ns: dazu(z+p*w,d*w*1.02,0,x,54+kraft); dazu(z+p*w,d*w,3,x-12,48+kraft)
    for p,d,ns in st.get('harmonie',[]):
        for i,x in enumerate(ns):
            dazu(z+p*w,d*w*1.01,3,x,44+kraft)
            if d<=.5 and len(ns)>2: dazu(z+p*w+i*.035,d*w,1,x,50)          # gebrochen, wie in den Noten: Harfe
            elif p==0 and teil!='R': dazu(z+i*.05,1.5,1,x,42)
        if chor and nr in(1,2,3,4) and d>=1: dazu(z+p*w,d*w,6,ns[0],36)
    for p,d,ns in st.get('mitte',[]):
        for x in ns: dazu(z+p*w,d*w,3,x,44+kraft)
    for p,d,ns in st.get('figur',[]):
        for x in ns:
            dazu(z+p*w,max(d,1)*w,1,x,(58 if len(ns)==1 else 46)+kraft*.4)
            if len(ns)==1: dazu(z+p*w,d*w,4,x,34)
            else: dazu(z+p*w,d*w,8,x,40+kraft)
    for p,d,ns in st.get('bass',[]):
        for x in ns: dazu(z+p*w,d*w,7 if x<=50 else 3,x,56+kraft*.7)
        dazu(z+p*w,min(d,2)*w,1,ns[0]+(12 if ns[0]<33 else 0),46)
    z+=n*w
ende=z-takte[form[-1]][0]; f=(T-NACHHALL)/(ende+2.2); sek=lambda s:s*f
er=[]
for a,d,k,n,v in l: er+=[(sek(a),1,k,n,v),(sek(a+d)-.01,0,k,n,0)]
er.sort(key=lambda e:(e[0],e[1])); mid=mido.MidiFile(ticks_per_beat=480); trk=mido.MidiTrack(); mid.tracks.append(trk); trk.append(mido.MetaMessage('set_tempo',tempo=500000))
for k,(p,laut,seite,hall) in STIMMEN.items():
    trk.append(mido.Message('program_change',channel=k,program=p))
    for c,w in((7,laut),(10,seite),(91,hall)): trk.append(mido.Message('control_change',channel=k,control=c,value=w))
offen={}; t=0
for s,an,k,n,v in er:
    if an: offen[k,n]=offen.get((k,n),0)+1
    else:
        offen[k,n]-=1
        if offen[k,n]>0: continue
    d=max(0,int(round(s*960))-t); t+=d; trk.append(mido.Message('note_on' if an else 'note_off',channel=k,note=n,velocity=v,time=d))
mid.save(ziel+'.mid')
sf='/usr/share/sounds/sf3/MuseScore_General_Full.sf3'
subprocess.run(['fluidsynth','-ni','-q','-g','0.6','-r','48000','-R','1','-C','0','-o','synth.reverb.room-size=0.82','-o','synth.reverb.level=0.65','-o','synth.reverb.width=0.9','-F',ziel+'.roh.wav',sf,ziel+'.mid'],check=True)
# Höhen zurück, damit die Stimme Platz hat; auf Länge schneiden und ausblenden
subprocess.run(['ffmpeg','-v','error','-y','-i',ziel+'.roh.wav','-af',f'highpass=f=40,equalizer=f=2600:t=q:w=1.1:g=-3,treble=g=-2:f=7000,apad,atrim=0:{T},afade=t=out:st={T-1.6}:d=1.6,loudnorm=I=-20:TP=-3:LRA=7','-ar','48000',ziel],check=True)
