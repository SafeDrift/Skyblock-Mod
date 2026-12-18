"""Draw original SafeDrift shield monogram with a high-contrast launcher tile."""
from PIL import Image,ImageDraw,ImageFilter
from pathlib import Path
size=1024
im=Image.new('RGBA',(size,size));d=ImageDraw.Draw(im)
d.rounded_rectangle((48,48,976,976),radius=196,fill='#101923',outline='#384e61',width=14)
d.rounded_rectangle((70,70,954,954),radius=176,outline='#1e3345',width=8)
# Original hexagonal shield shape, thicker at small sizes.
outer=[(512,128),(855,302),(855,634),(512,892),(169,634),(169,302)]
d.polygon(outer,fill='#36d5ff')
inner=[(512,186),(802,335),(802,607),(512,828),(222,607),(222,335)]
d.polygon(inner,fill='#142c3c')
# An angular S, with broad strokes and deliberate negative space.
monogram=[(704,290),(392,290),(300,382),(300,544),(604,544),(646,586),(646,620),(600,666),(322,666),(322,753),(642,753),(734,661),(734,550),(645,461),(387,461),(387,421),(431,377),(704,377)]
d.polygon(monogram,fill='#59dcff')
# Small accent bevels, retaining a legible silhouette at 16–32 pixels.
d.line([(512,128),(855,302),(855,414)],fill='#bcf4ff',width=10)
target=Path(__file__).resolve().parents[1]/'src/main/resources/assets/safedrift'
im.resize((512,512),Image.Resampling.LANCZOS).save(target/'logo-hd.png')
im.resize((128,128),Image.Resampling.LANCZOS).save(target/'icon.png')
