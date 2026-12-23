package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** The sprint lane at the Fuorigrotta sports ground. */
final class FootballSports {
    private static final Map<UUID, Long> SPRINT = new HashMap<>();
    private static final AttachmentType<Integer> BEST_SPRINT = record("sprint_record");

    private static AttachmentType<Integer> record(String name) {
        return AttachmentRegistry.<Integer>builder().persistent(Codec.INT).copyOnDeath().buildAndRegister(Napuli.id(name));
    }

    static void register() {
        CommandRegistrationCallback.EVENT.register((d,c,e)->{
            d.register(Commands.literal("atletica").executes(ctx->beginSprint(ctx.getSource().getPlayerOrException())));
        });
        ServerTickEvents.END_SERVER_TICK.register(server->server.getPlayerList().getPlayers().forEach(FootballSports::tick));
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->clear(handler.getPlayer()));
    }

    private static boolean available(ServerPlayer p) {
        return p.level().dimension()==NapoliMap.LEVEL&&p.isAlive()&&!p.isPassenger()&&!p.isSpectator()
                &&!Carabinieri.isJailed(p)&&!FootballPractice.isPlaying(p);
    }

    private static int beginSprint(ServerPlayer p) {
        if(!available(p))return 0;
        clear(p);
        BlockPos start=FootballGround.START_RUN;
        p.teleportTo(p.level(),start.getX()+.5,start.getY(),start.getZ()+.5,java.util.Set.of(),0,0,true);
        SPRINT.put(p.getUUID(),-1L);
        note(p,"Atletica · Corri fino alla linea bianca in fondo. Il tempo parte quando lasci la linea.");
        return 1;
    }

    private static void tick(ServerPlayer p) {
        if(!available(p)){clear(p);return;}
        Long start=SPRINT.get(p.getUUID());
        if(start==null)return;
        double progress=p.getZ()-(FootballGround.START_RUN.getZ()+.5);
        if(Math.abs(p.getX()-(FootballGround.START_RUN.getX()+.5))>1.25||Math.abs(p.getY()-FootballGround.Y)>1.8||progress< -1||progress>18){
            clear(p);return;
        }
        if(start<0){
            if(progress>.4)SPRINT.put(p.getUUID(),p.level().getGameTime());
            return;
        }
        long elapsed=p.level().getGameTime()-start;
        if(elapsed>200){clear(p);return;}
        if(p.getZ()>=FootballGround.FINISH_RUN.getZ()+.5){
            SPRINT.remove(p.getUUID());
            int best=p.getAttachedOrElse(BEST_SPRINT,Integer.MAX_VALUE);
            if(elapsed<best)p.setAttached(BEST_SPRINT,(int)elapsed);
            note(p,String.format(java.util.Locale.ITALY,"Atletica · %.2f s · Record %.2f s",elapsed/20d,Math.min(best,elapsed)/20d));
        }
    }

    private static void clear(ServerPlayer p) {
        SPRINT.remove(p.getUUID());
    }

    private static void note(ServerPlayer p,String message) {
        NapoliNotice.show(p,Component.literal(message));
    }

    private FootballSports() {}
}
