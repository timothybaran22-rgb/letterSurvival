package letters;

import java.util.*;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.block.*;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.util.math.BlockPos;

public class LetterSurvival implements ModInitializer {
    private final Random rng = new Random();
    private boolean running;
    private int duration = 60, left, spin, wait, resultHold;
    private char letter;
    private List<Character> choices = List.of();
    private final ArrayDeque<Erase> jobs = new ArrayDeque<>();
    private record Area(ServerWorld world, int x, int z) {
        static Area of(ServerPlayerEntity p) {
            BlockPos b = p.getBlockPos();
            return new Area(p.getEntityWorld(), b.getX() & ~15, b.getZ() & ~15);
        }
    }
    private static class Erase {
        final Area area; int index;
        Erase(Area area) { this.area = area; }
    }
    @Override public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((d,r,e) -> d.register(CommandManager.literal("letters")
            .then(CommandManager.literal("start").executes(c -> {
                if (!running && jobs.isEmpty()) { running = true; wait = 0; resultHold=0; roll(c.getSource().getServer()); }
                return 1;
            }))
            .then(CommandManager.literal("stop").executes(c -> { running = false; say(c.getSource().getServer(), "Challenge stopped. Pending chunk deletion will finish."); return 1; }))
            .then(CommandManager.literal("skip").executes(c -> { if (running && jobs.isEmpty()) roll(c.getSource().getServer()); return 1; }))
            .then(CommandManager.literal("time").then(CommandManager.argument("seconds", IntegerArgumentType.integer(5,3600)).executes(c -> {
                duration = IntegerArgumentType.getInteger(c,"seconds"); say(c.getSource().getServer(), "Next rounds: " + duration + " seconds"); return 1;
            })))));
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> { running = false; jobs.clear(); });
    }
    private List<ServerPlayerEntity> players(MinecraftServer s) {
        return s.getPlayerManager().getPlayerList().stream().filter(p -> p.isAlive() && !p.isSpectator() && !p.isCreative()).toList();
    }
    private void say(MinecraftServer s, String msg) {
        for (var p : s.getPlayerManager().getPlayerList()) p.sendMessage(Text.literal(msg),false);
    }
    private void hud(MinecraftServer s, String msg) {
        for (var p : s.getPlayerManager().getPlayerList()) p.sendMessage(Text.literal(msg),true);
    }
    private void title(ServerPlayerEntity p, String main, String sub, int stay) {
        p.networkHandler.sendPacket(new TitleFadeS2CPacket(0,stay,0));
        p.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal(sub)));
        p.networkHandler.sendPacket(new TitleS2CPacket(Text.literal(main)));
    }
    private void titleAll(MinecraftServer s, String main, String sub, int stay) {
        for (var p : players(s)) title(p,main,sub,stay);
    }
    private char initial(BlockState b) {
        return Character.toUpperCase(Registries.BLOCK.getId(b.getBlock()).getPath().charAt(0));
    }
    private Set<Character> scan(Area a) {
        Set<Character> found = new HashSet<>();
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int y=a.world.getBottomY(); y<=a.world.getTopYInclusive(); y++)
            for(int z=0;z<16;z++) for(int x=0;x<16;x++) {
                pos.set(a.x+x,y,a.z+z);
                BlockState b=a.world.getBlockState(pos);
                if (!b.isAir() && b.getFluidState().isEmpty() && !b.getCollisionShape(a.world,pos).isEmpty()) found.add(initial(b));
            }
        return found;
    }
    private void roll(MinecraftServer s) {
        Set<Character> common = null;
        Set<Area> areas = new HashSet<>();
        for(var p:players(s)) areas.add(Area.of(p));
        for(var a:areas) { var letters=scan(a); if(common==null) common=letters; else common.retainAll(letters); }
        if(common==null || common.isEmpty()) { spin=0; left=0; wait=100; hud(s,"No shared letter. Move to solid chunks!"); return; }
        choices=new ArrayList<>(common); resultHold=0; spin=40; left=duration*20; wait=0;
    }
    private void tick(MinecraftServer s) {
        if (!jobs.isEmpty()) { eraseStep(); return; }
        if (resultHold>0) {
            if (--resultHold==0 && running) {
                wait=(60+rng.nextInt(241))*20;
                say(s,"Next round in " + (wait/20) + " seconds.");
            }
            return;
        }
        if (!running) return;
        if (players(s).isEmpty()) return;
        if (wait>0) {
            if (--wait==0) roll(s);
            else if (wait%20==0) {
                int seconds=wait/20;
                hud(s,String.format("§aNext letter in %d:%02d",seconds/60,seconds%60));
            }
            return;
        }
        if (spin>0) {
            if(spin%3==0) titleAll(s, ""+(char)('A'+rng.nextInt(26)), "Spinning...", 5);
            if(--spin==0) { letter=choices.get(rng.nextInt(choices.size())); say(s,"§eYour letter: §f"+letter); titleAll(s,""+letter,"§6Gone in "+duration+"s",25); }
            return;
        }
        if(left>0 && --left%20==0) titleAll(s,""+letter,"§6Gone in "+(left/20)+"s",25);
        if(left==0) {
            Set<Area> failed=new HashSet<>();
            for(var p:players(s)) {
                BlockState b=p.getEntityWorld().getBlockState(p.getBlockPos().down());
                boolean ok=p.isOnGround() && !b.isAir() && initial(b)==letter;
                p.sendMessage(Text.literal(ok?"§aCorrect!":"§cWrong block! Your chunk will disappear."),false);
                if(!ok) failed.add(Area.of(p));
                title(p,ok?"§aSafe!":"Gone!","",40);
            }
            for(var a:failed) jobs.add(new Erase(a));
            resultHold=40;
        }
    }
    private void eraseStep() {
        Erase job=jobs.peek(); Area a=job.area;
        int height=a.world.getTopYInclusive()-a.world.getBottomY()+1;
        BlockPos.Mutable pos=new BlockPos.Mutable();
        for(int n=0;n<4096 && job.index<height*256;n++,job.index++) {
            int i=job.index;
            pos.set(a.x+(i&15),a.world.getTopYInclusive()-(i>>8),a.z+((i>>4)&15));
            if(!a.world.getBlockState(pos).isAir()) a.world.setBlockState(pos,Blocks.AIR.getDefaultState(),Block.NOTIFY_LISTENERS | Block.FORCE_STATE | Block.SKIP_DROPS);
        }
        if(job.index>=height*256) jobs.remove();
    }
}
