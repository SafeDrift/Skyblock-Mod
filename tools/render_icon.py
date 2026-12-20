"""Original SafeDrift shield monogram; transparent, crisp, consistent silhouette."""
from PIL import Image, ImageDraw
from pathlib import Path
N=2048
scale=N/1024
def pts(p):return [(round(x*scale),round(y*scale)) for x,y in p]
mask=Image.new('L',(N,N)); d=ImageDraw.Draw(mask)
outer=[(512,72),(902,272),(902,626),(512,952),(122,626),(122,272)]
inner=[(512,132),(844,304),(844,599),(512,878),(180,599),(180,304)]
d.polygon(pts(outer),fill=255);d.polygon(pts(inner),fill=0)
# Stroke-defined angular S, centered within the shield with generous negative space.
s=[(696,305),(389,305),(311,383),(311,485),(365,539),(613,539),(659,585),(659,626),(613,672),(328,672),(328,728),(638,728),(715,651),(715,560),(638,483),(388,483),(367,462),(367,406),(412,361),(696,361)]
d.polygon(pts(s),fill=255)
image=Image.new('RGBA',(N,N)); grad=Image.new('RGB',(1,N))
for y in range(N):
 t=y/(N-1); grad.putpixel((0,y),(round(131-91*t),round(238-44*t),round(255-11*t)))
gradient=grad.resize((N,N)).convert('RGBA');gradient.putalpha(mask)
# Slightly dark shield interior, no square tile or fake bevel.
inside=Image.new('RGBA',(N,N));ImageDraw.Draw(inside).polygon(pts(inner),fill=(13,28,40,240))
image=Image.alpha_composite(inside,gradient)
target=Path(__file__).resolve().parents[1]/'src/main/resources/assets/safedrift'
for filename,size in [('logo-hd.png',512),('icon.png',128)]:
 image.resize((size,size),Image.Resampling.LANCZOS).save(target/filename,optimize=True)
