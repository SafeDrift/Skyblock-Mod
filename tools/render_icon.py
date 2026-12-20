"""Extract the existing SafeDrift Server Manager emblem. Requires ImageMagick CLI.
Pass the original 2172x724 SafeDrift Server Manager Logo(1).png artwork.
No newly drawn shield or logo; preserve the original emblem.
"""
import subprocess,sys,tempfile
from pathlib import Path
if len(sys.argv)!=2:raise SystemExit("usage: python tools/render_icon.py ORIGINAL_MANAGER_LOGO.png")
source=Path(sys.argv[1]).resolve()
out=Path(__file__).resolve().parents[1]/"src/main/resources/assets/safedrift"
def run(*args):subprocess.run(["convert",*map(str,args)],check=True)
with tempfile.TemporaryDirectory() as d:
    crop=Path(d)/"crop.png";alpha=Path(d)/"alpha.png"
    run(source,"-crop","510x355+202+170","+repage",crop)
    run(crop,"-fx","max(0,min(1,(b-0.18)*4))","-colorspace","gray","-alpha","off",alpha)
    run(crop,alpha,"-compose","CopyOpacity","-composite","-compose","Over","-resize","490x490","-gravity","center","-background","none","-extent","512x512","PNG32:"+str(out/"logo-hd.png"))
    run(out/"logo-hd.png","-resize","128x128","PNG32:"+str(out/"icon.png"))
