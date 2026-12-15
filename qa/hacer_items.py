"""Arma schems/items.litematic para el guion `items` (pip install litemapy). El mundo lo arma el driver con /setblock."""
from pathlib import Path
from nbtlib import Byte, Compound, Int, List, String
from litemapy import BlockState, Region, TileEntity

def it(slot, item, n, comp=None):
    c = {"Slot": Byte(slot), "id": String("minecraft:" + item), "count": Int(n)}
    if comp: c["components"] = Compound(comp)
    return Compound(c)

def shulker(n):
    return {"minecraft:container": List[Compound]([Compound({"slot": Int(0), "item": Compound({"id": String("minecraft:diamond"), "count": Int(n)})})])}

H = [it(s, "stick", 1) for s in range(1, 5)]
CASOS = {  # x: (bloque, props, id, items)
    0: ("hopper", {"facing": "down", "enabled": "true"}, "hopper", [it(0, "quartz", 41)] + H),
    1: ("hopper", {"facing": "down", "enabled": "true"}, "hopper", [it(0, "iron_ingot", 41)] + H),
    2: ("hopper", {"facing": "down", "enabled": "true"}, "hopper", [it(0, "iron_ingot", 41)] + H),
    3: ("chest", {"facing": "north", "type": "single", "waterlogged": "false"}, "chest", []),
    4: ("barrel", {"facing": "up", "open": "false"}, "barrel", [it(0, "stone", 64), it(1, "stone", 32)]),
    5: ("dropper", {"facing": "up", "triggered": "false"}, "dropper", [it(0, "cobblestone", 1)]),
    6: ("chest", {"facing": "north", "type": "single", "waterlogged": "false"}, "chest", [it(0, "shulker_box", 1, shulker(5))]),
    7: ("trapped_chest", {"facing": "north", "type": "single", "waterlogged": "false"}, "trapped_chest", [it(0, "shulker_box", 1, shulker(5))]),
    8: ("furnace", {"facing": "north", "lit": "false"}, "furnace", [it(1, "coal", 8)]),
    10: ("chest", {"facing": "north", "type": "left", "waterlogged": "false"}, "chest", [it(3, "gold_ingot", 7)]),
    11: ("chest", {"facing": "north", "type": "right", "waterlogged": "false"}, "chest", []),
}
def region(x, y, z, w):
    r = Region(x, y, z, w, 1, 1)
    return r
def poner(r, x, bloque, props, tid, items):
    r[x, 0, 0] = BlockState("minecraft:" + bloque, **props)
    r.tile_entities.append(TileEntity(Compound({"id": String("minecraft:" + tid), "x": Int(x), "y": Int(0), "z": Int(0), "Items": List[Compound](items)})))

arriba = region(0, 0, 0, 12)
for x, caso in CASOS.items(): poner(arriba, x, *caso)
abajo = region(0, -2, 0, 1)  # bajo Y=-60: ahi el pedido por chunk de Litematica no llega
poner(abajo, 0, *CASOS[0])
from litemapy import Schematic
s = Schematic(name="items", author="banco", regions={"arriba": arriba, "abajo": abajo}, mc_version=3953)
dest = Path(__file__).resolve().parent / "schems"; dest.mkdir(exist_ok=True)
s.save(str(dest / "items.litematic")); print("ok", dest / "items.litematic")
