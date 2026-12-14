package dev.napuli;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Coordinates are shared by the architect, the roster, the escort and interactions. */
enum PrisonRoom {
    KITCHEN(110,-1,"Cucina","Preparazione",Blocks.WATER_CAULDRON,Blocks.SMOKER,Blocks.BARREL),
    DINING(110,1,"Refettorio","Distribuzione"),
    LAUNDRY(90,-1,"Lavanderia","Biancheria",Blocks.WATER_CAULDRON,Blocks.LOOM,Blocks.BARREL),
    WORKSHOP(90,1,"Falegnameria","Laboratorio",Blocks.BARREL,Blocks.CRAFTING_TABLE,Blocks.COMPOSTER),
    ART(70,-1,"Atelier","Disegno"),
    MUSIC(70,1,"Sala musica","Prove"),
    BARRACKS(50,-1,"Alloggi","Agenti",true),
    MESS(50,1,"Mensa agenti","Dispensa",true),
    RECREATION(162,-1,"Sala giochi","Scacchi"),
    LIBRARY(162,1,"Biblioteca","Lettura"),
    SCHOOL(182,-1,"Aula corsi","Formazione"),
    FITNESS(182,1,"Palestra","Allenamento"),
    VISITS(202,-1,"Colloqui","Famiglie"),
    CHAPEL(202,1,"Cappella","Raccoglimento"),
    OFFICE(222,-1,"Comando","Uffici",true),
    LOUNGE(222,1,"Sala agenti","Riposo",true);

    final int x, side;
    final String name, service;
    final boolean staff;
    final Block[] stations;

    PrisonRoom(int x,int side,String name,String service,Block... stations) {
        this(x,side,name,service,false,stations);
    }

    PrisonRoom(int x,int side,String name,String service,boolean staff,Block... stations) {
        this.x=x;
        this.side=side;
        this.name=name;
        this.service=service;
        this.staff=staff;
        this.stations=stations;
    }

    BlockPos at(int across,int depth) { return new BlockPos(x+across,64,51+side*(3+depth)); }
    BlockPos door() { return at(0,0); }
    BlockPos station(int index) { return at((index-1)*3,5); }

    static PrisonRoom at(BlockPos pos) {
        for (var room:values()) {
            int depth=(pos.getZ()-room.door().getZ())*room.side;
            if (Math.abs(pos.getX()-room.x)<=9 && depth>=0 && depth<=23) return room;
        }
        return null;
    }
}
