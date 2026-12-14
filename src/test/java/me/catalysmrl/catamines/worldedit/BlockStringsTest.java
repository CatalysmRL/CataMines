package me.catalysmrl.catamines.worldedit;

import org.enginehub.linbus.format.snbt.LinStringIO;
import org.enginehub.linbus.tree.LinCompoundTag;
import org.enginehub.linbus.tree.LinListTag;
import org.enginehub.linbus.tree.LinTagType;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BlockStringsTest {

    private static LinCompoundTag nbt(String snbt) {
        return LinStringIO.readFromStringUsing(snbt, LinCompoundTag::readFrom);
    }

    private static LinCompoundTag after(String block) {
        return nbt(block.substring(block.indexOf('{')));
    }

    @Test
    void plainItemIsJustTheBlock() {
        assertEquals("stone", BlockStrings.fromItem(nbt("{id:\"minecraft:stone\",count:1}"), "stone"));
        assertEquals("stone", BlockStrings.fromItem(nbt("{id:\"minecraft:stone\",count:1}").toBuilder()
                .put("components", LinCompoundTag.builder().build()).build(), "stone"));
    }

    @Test
    void headKeepsItsSkin() {
        String block = BlockStrings.fromItem(nbt("""
                {id:"minecraft:player_head",count:1,components:{"minecraft:profile":{properties:[{name:"textures",value:"abc"}]}}}"""),
                "player_head");
        assertEquals(nbt("{profile:{properties:[{name:\"textures\",value:\"abc\"}]}}"), after(block));
        assertEquals("player_head", BlockStrings.typeOf(block));
    }

    @Test
    void containerItemsGetSlots() {
        String block = BlockStrings.fromItem(nbt("""
                {id:"minecraft:chest",count:1,components:{"minecraft:container":[{slot:3,item:{id:"minecraft:diamond",count:5}}]}}"""),
                "chest");
        assertEquals(nbt("{Items:[{id:\"minecraft:diamond\",count:5,Slot:3b}]}"), after(block));
    }

    @Test
    void blockStateAndEntityData() {
        String block = BlockStrings.fromItem(nbt("""
                {id:"minecraft:furnace",count:1,components:{"minecraft:block_state":{lit:"true"},"minecraft:block_entity_data":{id:"minecraft:furnace",x:1,y:2,z:3,CookTime:5s}}}"""),
                "furnace");
        assertEquals("furnace[lit=true]", block.substring(0, block.indexOf('{')));
        assertEquals(nbt("{CookTime:5s}"), after(block));
    }

    @Test
    void worldBlockLosesItsPosition() {
        assertEquals("oak_stairs[facing=north]",
                BlockStrings.fromWorld("minecraft:oak_stairs", Map.of("facing", "north"), null));
        // A chest with no items is just a chest: empty lists can't be read back
        String chest = BlockStrings.fromWorld("minecraft:chest", Map.of(), nbt("{id:\"minecraft:chest\",x:5,y:6,z:7}")
                .toBuilder().put("Items", LinListTag.empty(LinTagType.compoundTag())).putString("Lock", "k").build());
        assertEquals(nbt("{Lock:\"k\"}"), after(chest));
        assertEquals("redstone_ore", BlockStrings.fromWorld("minecraft:redstone_ore", Map.of(), nbt("{x:1,y:2,z:3}")));
    }

    @Test
    void headPlacedFromANamedItemReadsBack() {
        // A head in the world keeps its item's name, which has an empty "text"
        LinCompoundTag head = nbt("""
                {x:1,y:2,z:3,custom_name:{text:"",extra:[{text:"Skull of \\"Cat\\"",bold:0b}]},
                 profile:{id:[I;1,2,3,4],properties:[{name:"textures",value:"abc=",signature:"a/b+c="}]},
                 'minecraft:x':1.5d,f:0.1f,l:[L;5L]}""");
        String block = BlockStrings.fromWorld("minecraft:player_head", Map.of("rotation", "2"), head);
        assertEquals("player_head[rotation=2]", block.substring(0, block.indexOf('{')));
        LinCompoundTag expected = head.toBuilder().remove("x").remove("y").remove("z").build();
        assertEquals(expected, after(block));
    }

    @Test
    void typeOfIgnoresStatesAndData() {
        assertEquals("oak_stairs", BlockStrings.typeOf("minecraft:Oak_Stairs[facing=north]{a:1}"));
        assertEquals("player_head", BlockStrings.typeOf("player_head|Notch"));
    }
}
