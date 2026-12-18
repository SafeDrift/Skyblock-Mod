"""Canonical pet families matched to the SafeDrift website tracker."""
WISPS={'DROPLET_WISP','FROST_WISP','GLACIAL_WISP','SUBZERO_WISP'}
def family(t):return 'WISP' if t in WISPS else t
