package dev.napuli;

import com.mojang.brigadier.CommandDispatcher;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.level.storage.LevelResource;
import oshi.ffm.SystemInfo;
import oshi.hardware.HardwareAbstractionLayer;

final class ServerHardwareCommand {
    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("napolihardware")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .executes(context -> show(context.getSource())));
    }

    private static int show(CommandSourceStack source) {
        var server = source.getServer();
        Path save = server.getWorldPath(LevelResource.ROOT);
        CompletableFuture.supplyAsync(() -> report(save), Util.ioPool())
                .whenCompleteAsync((lines, failure) -> {
                    if (failure != null) {
                        Napuli.LOGGER.warn("Could not read the server hardware", failure);
                        source.sendFailure(Component.literal("Dati hardware del server non disponibili."));
                        return;
                    }
                    source.sendSuccess(() -> Component.literal("Hardware del server"), false);
                    for (String line : lines) source.sendSuccess(() -> Component.literal(line), false);
                }, server);
        return 1;
    }

    private static List<String> report(Path save) {
        List<String> lines = new ArrayList<>();
        lines.add("Sistema: " + System.getProperty("os.name") + " " + System.getProperty("os.version")
                + " (" + System.getProperty("os.arch") + ")");
        var jvm = Runtime.getRuntime();
        lines.add("Java " + Runtime.version() + " · " + jvm.availableProcessors() + " processori logici disponibili"
                + " · heap usata " + size(jvm.totalMemory() - jvm.freeMemory())
                + " / allocata " + size(jvm.totalMemory()) + " / massima " + size(jvm.maxMemory()));
        try {
            var volume = Files.getFileStore(save);
            lines.add("Volume del salvataggio (" + volume.type() + "): " + size(volume.getUsableSpace())
                    + " disponibili su " + size(volume.getTotalSpace()));
        } catch (IOException | SecurityException e) {
            lines.add("Volume del salvataggio: dati non disponibili");
        }

        HardwareAbstractionLayer hardware;
        try {
            hardware = new SystemInfo().getHardware();
        } catch (RuntimeException | LinkageError e) {
            lines.add("CPU, RAM, GPU e dischi: dati non disponibili");
            return lines;
        }
        section(lines, "CPU", () -> {
            var cpu = hardware.getProcessor();
            var id = cpu.getProcessorIdentifier();
            lines.add("CPU: " + id.getName() + " (" + id.getVendor() + ") · " + cpu.getPhysicalPackageCount()
                    + " socket, " + cpu.getPhysicalProcessorCount() + " core, " + cpu.getLogicalProcessorCount()
                    + " thread · max " + frequency(cpu.getMaxFreq()));
        });
        section(lines, "RAM", () -> {
            var ram = hardware.getMemory();
            lines.add("RAM di sistema: " + size(ram.getAvailable()) + " disponibili su " + size(ram.getTotal()));
            var modules = ram.getPhysicalMemory();
            if (modules.isEmpty()) lines.add("Moduli RAM: nessun dato esposto dal sistema");
            for (var module : modules) {
                lines.add("RAM " + module.getBankLabel() + ": " + size(module.getCapacity()) + " " + module.getMemoryType()
                        + " · " + frequency(module.getClockSpeed()) + " · " + module.getManufacturer() + " " + module.getPartNumber());
            }
        });
        section(lines, "Scheda madre", () -> {
            var board = hardware.getComputerSystem().getBaseboard();
            lines.add("Scheda madre: " + board.getManufacturer() + " " + board.getModel() + " (rev. " + board.getVersion() + ")");
        });
        section(lines, "GPU", () -> {
            var cards = hardware.getGraphicsCards();
            if (cards.isEmpty()) lines.add("GPU: nessuna scheda rilevata");
            for (var card : cards) {
                lines.add("GPU: " + card.getName() + " (" + card.getVendor() + ") · VRAM " + size(card.getVRam())
                        + " · " + card.getVersionInfo());
            }
        });
        section(lines, "Dischi", () -> {
            var disks = hardware.getDiskStores();
            if (disks.isEmpty()) lines.add("Dischi: nessun dispositivo rilevato");
            for (var disk : disks) lines.add("Disco " + disk.getName() + ": " + disk.getModel() + " · " + size(disk.getSize()));
        });
        return lines;
    }

    private static void section(List<String> lines, String label, Runnable query) {
        try {
            query.run();
        } catch (RuntimeException | LinkageError e) {
            lines.add(label + ": dati non disponibili");
        }
    }

    private static String size(long bytes) {
        return bytes < 0 ? "n/d" : String.format(Locale.ITALY, "%.2f GiB", bytes / (double) (1L << 30));
    }

    private static String frequency(long hz) {
        return hz <= 0 ? "n/d" : String.format(Locale.ITALY, "%.2f GHz", hz / 1e9);
    }

    private ServerHardwareCommand() {}
}
