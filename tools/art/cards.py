# Karta rasmlari: bitta manba -> SVG ko'rinish va Kotlin (gen_kotlin.py)
RED="#C4122F"; INK="#1C1B22"; GOLD="#F2A81D"; SKIN="#F3C9A0"; SKIN2="#DDA87C"; BLUE="#2B4BC7"; WHITE="#FFFFFF"; HAIR="#2A1A17"; ROSE="#D9455F"
SUIT={ # 100x100
 'spade':"M50 5 C57 24 91 40 91 63 C91 77 81 85 70 85 C62 85 56 81 53 75 C54 85 57 91 63 95 L37 95 C43 91 46 85 47 75 C44 81 38 85 30 85 C19 85 9 77 9 63 C9 40 43 24 50 5 Z",
 'club':"M50 6 C61 6 70 15 70 26 C70 31 68 36 65 39 C68 38 71 37 74 37 C85 37 94 46 94 58 C94 70 85 79 74 79 C65 79 57 74 53 67 C54 80 57 89 63 95 L37 95 C43 89 46 80 47 67 C43 74 35 79 26 79 C15 79 6 70 6 58 C6 46 15 37 26 37 C29 37 32 38 35 39 C32 36 30 31 30 26 C30 15 39 6 50 6 Z",
 'diamond':"M50 3 C59 20 71 36 86 50 C71 64 59 80 50 97 C41 80 29 64 14 50 C29 36 41 20 50 3 Z",
 'heart':"M50 94 C22 68 7 51 7 32 C7 17 18 8 30 8 C39 8 46 13 50 22 C54 13 61 8 70 8 C82 8 93 17 93 32 C93 51 78 68 50 94 Z"}
# yarim figura: (path, rol). rol: S=mast rangi, G=oltin, K=teri, k=teri soyasi, W=oq, H=soch, B=ko'k, R=qizg'ish, I=siyoh; "x:n" = chiziq n qalinlikda
def robe(kind):
    p=[("M16 73 C17 62 24 57 40 52 L60 52 C76 57 83 62 84 73 Z",'S')]
    # adras yo'llari
    for x in (24,33,67,76):
        p.append((f"M{x} 73 L{x-3} 69.5 L{x} 66 L{x-3} 62.5 L{x} 59.5 L{x+3} 62.5 L{x} 66 L{x+3} 69.5 Z",'G'))
        p.append((f"M{x} 71 L{x-1.2} 69.5 L{x} 68 L{x+1.2} 69.5 Z M{x} 64 L{x-1.2} 62.6 L{x} 61.2 L{x+1.2} 62.6 Z",'W'))
    return p
FACE=[("M44 42 L56 42 L56.5 53 L50 60 L43.5 53 Z",'k'),("M50 22.5 C57.5 22.5 60.5 28 60.5 34.5 C60.5 42 56 49 50 49 C44 49 39.5 42 39.5 34.5 C39.5 28 42.5 22.5 50 22.5 Z",'K')]
EYES=[("M43.6 34.9 C44.6 33.9 46.6 33.9 47.6 34.9 C46.6 35.9 44.6 35.9 43.6 34.9 Z M52.4 34.9 C53.4 33.9 55.4 33.9 56.4 34.9 C55.4 35.9 53.4 35.9 52.4 34.9 Z",'I'),("M50 35.5 L49.2 39.6 L50.7 39.9",'k:0.9')]
KING=robe('K')+[("M40 52 L50 66 L60 52 L64 53.5 L50 73 L36 53.5 Z",'W')]+FACE+[
 ("M39.6 36 C40 45 43 53 50 58.5 C57 53 60 45 60.4 36 C58.4 40.5 56 41.6 53.4 41.4 C51.4 41.2 50.6 41.9 50 42.4 C49.4 41.9 48.6 41.2 46.6 41.4 C44 41.6 41.6 40.5 39.6 36 Z",'H'),
 ("M47.6 44.2 C49 43.6 51 43.6 52.4 44.2 C51 45.4 49 45.4 47.6 44.2 Z",'R')]+EYES+[
 ("M42.8 32.4 C44 31.2 46.4 31.2 48 32.2 M52 32.2 C53.6 31.2 56 31.2 57.2 32.4",'H:1.3'),
 # salla
 ("M36 28.5 C33 20 39 12.5 50 12.5 C61 12.5 67 20 64 28.5 C60 31 55 30.4 50 27 C45 30.4 40 31 36 28.5 Z",'W'),
 ("M36.6 25.5 C43 26 52 21 57.5 14.6 M36.4 21 C42 21.4 48.5 17.6 52 13 M63.8 25.4 C59.5 25.4 55 23.8 52.6 21.6",'S:1.1'),
 ("M50 20 C52.6 20 54 21.8 54 24 C54 26.6 52 28.4 50 29.6 C48 28.4 46 26.6 46 24 C46 21.8 47.4 20 50 20 Z",'G'),
 ("M50 22.4 A1.9 1.9 0 1 0 50 26.2 A1.9 1.9 0 1 0 50 22.4 Z",'S'),
 ("M50 20 C47.5 14 49 8 54.5 5.5 C53.4 8 55.4 10 53.8 13 C52.8 15.6 51 17 50 20 Z",'G')]
QUEEN=[("M37 30 C34 44 33 60 34 73 L41 73 C42 62 41.4 50 41 40 Z M63 30 C66 44 67 60 66 73 L59 73 C58 62 58.6 50 59 40 Z",'H')]+robe('D')+[
 ("M43 52 C44 59 47 62.5 50 63.5 C53 62.5 56 59 57 52 L60.5 52 C60 62 55 68.4 50 69.6 C45 68.4 40 62 39.5 52 Z",'W')]+FACE+[
 ("M39.2 38 C36.6 27 41 18.6 50 18.6 C59 18.6 63.4 27 60.8 38 C61 31 58 26.4 50 24.6 C42 26.4 39 31 39.2 38 Z",'H'),
 ("M37.4 40 C36 50 35.4 62 36.6 73 L41 73 C41.6 64 40.6 52 40.2 43 Z M62.6 40 C64 50 64.6 62 63.4 73 L59 73 C58.4 64 59.4 52 59.8 43 Z",'H'),
 ("M36.6 47 L40.6 50 M36.2 53 L40.8 56 M36.2 59 L41 62 M36.4 65 L41.2 68 M63.4 47 L59.4 50 M63.8 53 L59.2 56 M63.8 59 L59 62 M63.6 65 L58.8 68",'R:1')]+EYES+[
 ("M42.8 32 C44.4 30.6 46.6 30.6 48.2 31.6 M51.8 31.6 C53.4 30.6 55.6 30.6 57.2 32",'H:1'),
 ("M47.2 43.4 C48.4 42.6 49.4 42.6 50 43 C50.6 42.6 51.6 42.6 52.8 43.4 C51.4 45.2 48.6 45.2 47.2 43.4 Z",'R'),
 # tillaqosh va do'ppi
 ("M40.6 28.4 C43.6 25.4 47 25 50 27.6 C53 25 56.4 25.4 59.4 28.4 L59.8 25 C57 21.6 53.4 21 50 22.6 C46.6 21 43 21.6 40.2 25 Z",'G'),
 ("M50 27.4 L51.5 29.6 L50 31.6 L48.5 29.6 Z",'S'),
 ("M40.4 20.6 C41 13.6 45 11.4 50 11.4 C55 11.4 59 13.6 59.6 20.6 C56.6 18.6 53.4 18 50 18 C46.6 18 43.4 18.6 40.4 20.6 Z",'S'),
 ("M43.4 17.6 L45 14.6 L46.6 17 M48.4 16.6 L50 13.4 L51.6 16.6 M53.4 17 L55 14.6 L56.6 17.6",'G:1.1'),
 ("M39.4 40 L38.4 43.4 L40.4 43.4 Z M60.6 40 L59.6 43.4 L61.6 43.4 Z",'G')]
JACK=robe('V')+[("M41 52 L50 62 L59 52 L62.5 53 L51 67 L51 73 L49 73 L49 67 L37.5 53 Z",'W'),("M50 65 L51.2 66.4 L50 67.8 L48.8 66.4 Z M50 69 L51.2 70.4 L50 71.8 L48.8 70.4 Z",'G')]+FACE+[
 ("M39.4 34 C39 30 39.6 27.6 41 26 L42.4 26 C41.6 29 41 31 41 34.6 Z M60.6 34 C61 30 60.4 27.6 59 26 L57.6 26 C58.4 29 59 31 59 34.6 Z",'H')]+EYES+[
 ("M42.6 32 C44 30.4 46.6 30.6 48 31.8 M52 31.8 C53.4 30.6 56 30.4 57.4 32",'H:1.4'),
 ("M46.6 42.6 C48.4 44.6 51.6 44.6 53.4 42.6",'R:1.4'),
 ("M46.4 41 C47.8 40 49.4 40.2 50 40.9 C50.6 40.2 52.2 40 53.6 41 C52.4 41.4 51 41.6 50 41.4 C49 41.6 47.6 41.4 46.4 41 Z",'H'),
 # do'ppi
 ("M38.6 27 L41.4 13.6 C44 12 56 12 58.6 13.6 L61.4 27 C54 24.4 46 24.4 38.6 27 Z",'I'),
 ("M38.6 27 L39.3 23.8 C46 21.4 54 21.4 60.7 23.8 L61.4 27 C54 24.4 46 24.4 38.6 27 Z",'S'),
 ("M50 13.6 C47.6 15.6 47.4 18.4 50 20.4 C52.6 18.4 52.4 15.6 50 13.6 Z M43.6 14.6 C42 17 42.2 19.4 44.4 21 C46 18.8 45.8 16.4 43.6 14.6 Z M56.4 14.6 C58 17 57.8 19.4 55.6 21 C54 18.8 54.2 16.4 56.4 14.6 Z",'W'),
 ("M41 24.9 L42.6 24.3 M44.6 23.7 L46.2 23.4 M48.4 23.2 L50 23.2 M52 23.2 L53.6 23.4 M55.4 23.7 L57 24.2 M58.4 24.6 L59.6 25",'W:1')]
COURT={'K':KING,'D':QUEEN,'V':JACK}
L,R,M=43,81,62
PIPS={'6':[(L,30),(R,30),(L,73),(R,73),(L,116),(R,116)],
 '7':[(L,30),(R,30),(L,73),(R,73),(L,116),(R,116),(M,51.5)],
 '8':[(L,30),(R,30),(L,73),(R,73),(L,116),(R,116),(M,51.5),(M,94.5)],
 '9':[(L,25),(R,25),(L,57),(R,57),(L,89),(R,89),(L,121),(R,121),(M,73)],
 '10':[(L,25),(R,25),(L,57),(R,57),(L,89),(R,89),(L,121),(R,121),(M,41),(M,105)]}
def rolecolor(r,s):
    return {'S':RED if s in('heart','diamond') else INK,'G':GOLD,'K':SKIN,'k':SKIN2,'W':WHITE,'H':HAIR,'B':BLUE,'R':ROSE,'I':INK}[r]
def suit(s,cx,cy,size,flip=False):
    c=rolecolor('S',s); k=size/100
    t=f"translate({cx},{cy}) scale({k},{-k if flip else k}) translate(-50,-50)"
    return f'<path d="{SUIT[s]}" fill="{c}" transform="{t}"/>'
def half(rank,s):
    o=''
    for d,r in COURT[rank]:
        if ':' in r:
            a,w=r.split(':'); o+=f'<path d="{d}" fill="none" stroke="{rolecolor(a,s)}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round"/>'
        else: o+=f'<path d="{d}" fill="{rolecolor(r,s)}"/>'
    return o
def face(rank,s):
    col=rolecolor('S',s); o=f'<rect x="0.6" y="0.6" width="98.8" height="144.8" rx="9" fill="#fff" stroke="#CDBFC4" stroke-width="1.2"/>'
    if rank in PIPS:
        for x,y in PIPS[rank]: o+=suit(s,x,y,24 if rank in('9','10') else 27,y>74)
    elif rank=='T':
        o+=suit(s,60,80,58)
    else:
        o+='<defs><clipPath id="h"><rect x="19" y="0" width="62" height="73"/></clipPath></defs>'
        g=f'<g clip-path="url(#h)">{half(rank,s)}</g>'
        o+=f'<g transform="translate(12.5,0)"><rect x="19" y="7" width="62" height="132" rx="5" fill="#FFF6E3"/>'+g+f'<g transform="rotate(180 50 73)">{g}</g><rect x="19" y="71.6" width="62" height="2.8" fill="{GOLD}"/><rect x="19" y="7" width="62" height="132" rx="5" fill="none" stroke="{col}" stroke-width="1.2"/></g>'
    fs=32 if rank!='10' else 28
    o+=f'<text x="{4.2 if rank!="10" else 2.4}" y="29" font-family="Commissioner" font-weight="800" font-size="{fs}" fill="{col}" letter-spacing="{-3.4 if rank=="10" else 0}">{rank}</text>'+suit(s,14.5,44,20)
    return o
def loz(cx,cy,w,h,n):
    """adras: qirralari zinapoya-zinapoya cho'zilgan romb"""
    import math
    p=[]
    for (sx,sy) in ((1,-1),(1,1),(-1,1),(-1,-1)):
        q=[]
        for i in range(n+1):
            t=i/n; x=w*t; y=h*(1-t)
            q.append((x,y))
        if sx*sy<0: pass
        pts=[]
        rng=range(n) if (sx,sy) in((1,-1),(-1,1)) else range(n-1,-1,-1)
        for i in rng:
            x0,y0=q[i]; x1,y1=q[i+1]
            if (sx,sy) in((1,-1),(-1,1)): pts+= [(x0,y0),(x0+ (x1-x0)*.35,y1-h*.05),(x1,y1)]
            else: pts+= [(x1,y1),(x0+(x1-x0)*.35,y1-h*.05),(x0,y0)]
        p+=[(cx+sx*x,cy+sy*y) for x,y in pts]
    return "M"+" L".join(f"{x:.1f} {y:.1f}" for x,y in p)+" Z"
def back():
    o='<rect x="0.6" y="0.6" width="98.8" height="144.8" rx="9" fill="#fff" stroke="#CDBFC4" stroke-width="1.2"/><defs><clipPath id="b"><rect x="6" y="6" width="88" height="134" rx="5"/></clipPath></defs><g clip-path="url(#b)"><rect width="100" height="146" fill="#233E9E"/>'
    for cx,cy in ((50,73),(6,6),(94,6),(6,140),(94,140),):
        for w,h,c in ((41,58,'#FFFFFF'),(34,48,'#C4122F'),(25,36,'#F2A81D'),(17,25,'#233E9E'),(9,14,'#FFFFFF')):
            o+=f'<path d="{loz(cx,cy,w,h,6)}" fill="{c}"/>'
    return o+'</g>'
if __name__=='__main__':
    import cairosvg
    W=5;out='';n=0
    cards=[('K','spade'),('D','heart'),('V','club'),('T','spade'),('10','diamond'),('6','heart'),('7','club'),('9','spade'),('K','diamond'),('D','club')]
    for i,(r,s) in enumerate(cards+[('back','')]*2):
        f=(back() if r=='back' else face(r,s)).replace('id="h"',f'id="h{i}"').replace('#h)',f'#h{i})').replace('id="b"',f'id="b{i}"').replace('#b)',f'#b{i})')
        out+=f'<g transform="translate({10+(i%6)*110},{10+(i//6)*156})">{f}</g>'
    svg=f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 670 322" width="2010" height="966"><rect width="670" height="322" fill="#7B1733"/>{out}</svg>'
    open('cards.svg','w').write(svg); cairosvg.svg2png(bytestring=svg.encode(),write_to='cards.png')
