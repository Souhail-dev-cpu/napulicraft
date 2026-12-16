package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.*;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.*;

/** Timetables report the actual route vehicle and weather delay, rather than a fictitious fixed arrival. */
final class CityTransit {
    static int menu(ServerPlayer p){return CityNetwork.menu(p);}
    static void register(){CommandRegistrationCallback.EVENT.register((d,a,e)->d.register(Commands.literal("servizi").then(Commands.literal("trasporti").executes(c->menu(c.getSource().getPlayerOrException())))));}
    private CityTransit(){}
}
