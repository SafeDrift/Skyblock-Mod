"""Accessory baseline power and explicit family chains, shared with the website tracker."""
POWER={'COMMON':3,'UNCOMMON':5,'RARE':8,'EPIC':12,'LEGENDARY':16,'MYTHIC':22}
# Match the website's verified recombobulation transitions; DIVINE is not inferred.
NEXT=dict(zip(list(POWER)[:5],list(POWER)[1:6]))
FAMILIES=[('HOTSPOT_TALISMAN','HOTSPOT_RING','HOTSPOT_ARTIFACT'),('POWDER_OF_ONE','POWDER_OF_THE_FEW','POWDER_OF_THE_MANY','POWDER_OF_THE_PEOPLE')]
