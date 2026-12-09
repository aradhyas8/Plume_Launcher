from fontTools.ttLib import TTFont
import io
for f in ["fonts/inter.woff2","fonts/inter-tight.woff2"]:
    t=TTFont(f)
    upem=t["head"].unitsPerEm
    hmtx=t["hmtx"]
    cmap=t.getBestCmap()
    def adv(ch):
        g=cmap.get(ord(ch))
        return hmtx[g][0]/upem if g else None
    zero=adv("0")
    sample="Open your apps and resume your shows. Plume is free and open source. The quick brown fox jumps over the lazy dog while the TV hums quietly."
    widths=[adv(c) for c in sample if adv(c)]
    avg=sum(widths)/len(widths)
    print(f, "upem",upem,"zero",round(zero,3),"em  avg-char",round(avg,3),"em")
    for px in (17,20,16,15,14):
        print("   ",px,"px -> avg char",round(avg*px,2),"px ; 728px =",round(728/(avg*px),1),"chars ; 65ch_box_px(0-based)",round(65*zero*px))
