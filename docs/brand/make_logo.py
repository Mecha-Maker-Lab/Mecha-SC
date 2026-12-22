import cairosvg
from PIL import Image

def poly(pts): return "M" + " L".join(f"{x},{y}" for x,y in pts) + " Z"
def shift(pts,dx): return [(x+dx,y) for x,y in pts]

M = [(0,100),(0,12),(12,0),(34,0),(50,30),(66,0),(88,0),(100,12),(100,100),(76,100),(76,46),(58,76),(42,76),(24,46),(24,100)]
L = [(0,0),(24,0),(24,76),(70,76),(70,100),(10,100),(0,90)]
A = [(0,100),(0,22),(22,0),(68,0),(90,22),(90,100),(66,100),(66,72),(24,72),(24,100)]
A_hole = [(24,30),(66,30),(66,50),(24,50)]
B = [(0,0),(70,0),(88,16),(88,38),(78,50),(88,62),(88,84),(72,100),(0,100)]
B_h1 = [(24,22),(62,22),(62,40),(24,40)]
B_h2 = [(24,60),(62,60),(62,78),(24,78)]

x = {"M1":0,"M2":114,"L":228,"A":312,"B":416}
letters = poly(shift(M,x["M1"])) + poly(shift(M,x["M2"])) + poly(shift(L,x["L"])) \
        + poly(shift(A,x["A"])) + poly(shift(A_hole,x["A"])) \
        + poly(shift(B,x["B"])) + poly(shift(B_h1,x["B"])) + poly(shift(B_h2,x["B"]))
eye = poly(shift([(28,34),(62,34),(62,46),(28,46)], x["A"]))

def logo(dark_bg=True, tagline=True):
    bg = '<rect width="640" height="300" fill="#05070D"/>' if dark_bg else '<rect width="640" height="300" fill="#F2EFE8"/>'
    tag_col = "#C9D3E6" if dark_bg else "#14213F"
    tag = f'''
  <path d="M60 222 L580 222 L568 246 L48 246 Z" fill="#5A1424" stroke="#000" stroke-width="5"/>
  <text x="314" y="241" text-anchor="middle" font-family="Inter" font-weight="800" font-size="19" letter-spacing="9" fill="#F2E6E8">MECHA · MAKER · LAB</text>
  <path d="M560 222 L580 222 L568 246 L548 246 Z" fill="#FFC928"/>''' if tagline else ""
    return f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 640 300">
<defs>
 <linearGradient id="nav" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#2B4A86"/><stop offset=".48" stop-color="#1A2F5C"/><stop offset=".5" stop-color="#132449"/><stop offset="1" stop-color="#0B1733"/></linearGradient>
 <filter id="glow" x="-50%" y="-200%" width="200%" height="500%"><feGaussianBlur stdDeviation="5" result="b"/><feMerge><feMergeNode in="b"/><feMergeNode in="b"/><feMergeNode in="SourceGraphic"/></feMerge></filter>
</defs>
{bg}
<g transform="translate(70 70) skewX(-8)">
  <path d="{letters}" transform="translate(9 9)" fill="{'#5A1424' if dark_bg else '#000'}" fill-rule="evenodd" stroke="#000" stroke-width="6"/>
  <path d="{letters}" fill="none" fill-rule="evenodd" stroke="{'#5E7FBF' if dark_bg else '#000'}" stroke-width="13" stroke-linejoin="miter"/>
  <path d="{letters}" fill="url(#nav)" fill-rule="evenodd" stroke="#000" stroke-width="7" stroke-linejoin="miter" paint-order="stroke"/>
  <path d="{letters}" fill="none" fill-rule="evenodd" stroke="#6F8FC7" stroke-width="1.5" opacity=".55" transform="translate(0 0)"/>
  <g filter="url(#glow)"><path d="{eye}" fill="#FFC928"/></g>
  <path d="{poly(shift([(32,38),(58,38),(58,41),(32,41)],x['A']))}" fill="#FFF7C9"/>
</g>
{tag}
</svg>'''

for name, dark in (("mmlab_logo_dark", True), ("mmlab_logo_light", False)):
    s = logo(dark); open(name+".svg","w").write(s)
    cairosvg.svg2png(bytestring=s.encode(), write_to=name+".png", output_width=1280, output_height=600)
a=Image.open("mmlab_logo_dark.png"); b=Image.open("mmlab_logo_light.png")
sheet=Image.new("RGB",(1280,1220),"#888"); sheet.paste(a,(0,0)); sheet.paste(b,(0,620)); sheet.save("logo_preview.png")
print("ok")
