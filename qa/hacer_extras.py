"""Arma schems/extras.litematic para el guion `extras` (pip install litemapy). El mundo lo arma el driver."""
from pathlib import Path
from nbtlib import Byte, Compound, Double, Float, Int, List, String
from litemapy import BlockState, Entity, Region, Schematic, TileEntity


def item(name, n, slot=None, comp=None):
    c = {"id": String("minecraft:" + name), "count": Int(n)}
    if slot is not None: c["Slot"] = Byte(slot)
    if comp: c["components"] = Compound(comp)
    return Compound(c)


r = Region(0, 0, 0, 8, 3, 4)


def caja(x, bloque, props, items):
    r[x, 0, 0] = BlockState("minecraft:" + bloque, **props)
    r.tile_entities.append(TileEntity(Compound({"id": String("minecraft:" + bloque), "x": Int(x), "y": Int(0), "z": Int(0), "Items": List[Compound](items)})))


def entidad(name, x, y, z, **nbt):
    r.entities.append(Entity(Compound({"id": String("minecraft:" + name), "Pos": List[Double]([Double(x), Double(y), Double(z)]),
                                       "Rotation": List[Float]([Float(0), Float(0)]), "Motion": List[Double]([Double(0)] * 3), **nbt})))


shulker = {"minecraft:container": List[Compound]([Compound({"slot": Int(0), "item": item("diamond", 5)})])}
palo = {"minecraft:custom_name": String('"relleno"')}
caja(0, "chest", {"facing": "north", "type": "single", "waterlogged": "false"}, [item("stick", 20, 0), item("stick", 10, 5, palo)])
caja(1, "barrel", {"facing": "up", "open": "false"}, [item("shulker_box", 1, 0, shulker), item("chest", 2, 1)])
r[7, 1, 3] = BlockState("minecraft:stone")

for x in (0.5, 2.5, 4.5): entidad("minecart", x, 0, 2.5)
entidad("minecart", 6.5, 0, 2.5, Passengers=List[Compound]([Compound({"id": String("minecraft:armor_stand")})]))
entidad("chest_minecart", 3.5, 0, 1.5, Items=List[Compound]([item("gold_ingot", 10, 0)]))
entidad("armor_stand", 5.5, 0, 0.5, ArmorItems=List[Compound]([Compound(), Compound(), Compound(), item("diamond_helmet", 1)]))
entidad("cow", 2.5, 0, 0.5)
entidad("item", 2.5, 0, 0.5, Item=item("dirt", 7))
entidad("item_frame", 7.5, 1.5, 2.97, Facing=Byte(2), TileX=Int(7), TileY=Int(1), TileZ=Int(2), Item=item("clock", 1))
entidad("glow_item_frame", 6.97, 1.5, 3.5, Facing=Byte(4), TileX=Int(6), TileY=Int(1), TileZ=Int(3))

dest = Path(__file__).resolve().parent / "schems"
dest.mkdir(exist_ok=True)
Schematic(name="extras", author="banco", regions={"extras": r}, mc_version=3953).save(str(dest / "extras.litematic"))
print("ok", dest / "extras.litematic")
