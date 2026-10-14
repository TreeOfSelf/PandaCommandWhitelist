package me.TreeOfSelf.PandaCommandWhitelist;

import me.lucko.fabric.api.permissions.v0.Permissions;
import net.minecraft.commands.SharedSuggestionProvider;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.*;

public class CommandWhiteListConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("panda-command-whitelist");
    private static final String CONFIG_FILE = "PandaCommandWhitelist.json";
    private static final List<String> DEFAULT_COMMANDS = Arrays.asList("tell *", "me *", "msg *", "w *");
    private static final String DEFAULT_BLOCKED_MESSAGE = "That command is blocked or doesn't exist.";
    
    private static List<String> whitelistedCommands;
    private static Map<String, List<String>> permissionCommands = Map.of();
    private static String blockedMessage;

    public static class Config {
        public List<String> commands;
        // Permission node -> extra commands for players that have it, e.g. "pandacolors.namecolor": ["namecolor *"]
        public Map<String, List<String>> permissions;
        public String blockedMessage;
        
        public Config() {
            this.commands = new ArrayList<>(DEFAULT_COMMANDS);
            this.permissions = new LinkedHashMap<>();
            this.blockedMessage = DEFAULT_BLOCKED_MESSAGE;
        }
    }

    public static void init() {
        File configFile = new File(FabricLoader.getInstance().getConfigDir().toFile(), CONFIG_FILE);
        if (!configFile.exists()) {
            createDefaultConfig(configFile);
        }
        loadConfig(configFile);
    }

    private static void createDefaultConfig(File configFile) {
        try {
            configFile.getParentFile().mkdirs();
            FileWriter writer = new FileWriter(configFile);
            Config defaultConfig = new Config();
            new GsonBuilder().setPrettyPrinting().create().toJson(defaultConfig, writer);
            writer.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static void loadConfig(File configFile) {
        try {
            FileReader reader = new FileReader(configFile);
            Gson gson = new Gson();
            
            Object rawJson = gson.fromJson(reader, Object.class);
            reader.close();
            
            Config config;
            boolean needsConversion = false;
            
            if (rawJson instanceof List) {
                @SuppressWarnings("unchecked")
                List<String> oldCommands = (List<String>) rawJson;
                config = new Config();
                config.commands = new ArrayList<>(oldCommands);
                config.blockedMessage = DEFAULT_BLOCKED_MESSAGE;
                needsConversion = true;
            } else {
                reader = new FileReader(configFile);
                config = gson.fromJson(reader, Config.class);
                reader.close();
                
                if (config == null) {
                    config = new Config();
                }
            }

            whitelistedCommands = expand(config.commands != null ? config.commands : DEFAULT_COMMANDS);
            Map<String, List<String>> perms = new LinkedHashMap<>();
            if (config.permissions != null) {
                config.permissions.forEach((node, commands) -> {
                    if (node != null && !node.isBlank() && commands != null) perms.put(node.strip(), expand(commands));
                });
            } else {
                config.permissions = new LinkedHashMap<>();
                needsConversion = true;
            }
            permissionCommands = perms;

            blockedMessage = config.blockedMessage != null ? config.blockedMessage : DEFAULT_BLOCKED_MESSAGE;

            if (needsConversion) {
                saveConfig(configFile, config);
            }

        } catch (IOException e) {
            e.printStackTrace();
            whitelistedCommands = new ArrayList<>(DEFAULT_COMMANDS);
            blockedMessage = DEFAULT_BLOCKED_MESSAGE;
        }
    }

    // "x *" also allows plain "x"
    private static List<String> expand(List<String> commands) {
        List<String> out = new ArrayList<>();
        for (String cmd : commands) {
            if (cmd != null && !cmd.trim().isEmpty()) {
                out.add(cmd);
                if (cmd.endsWith(" *")) out.add(cmd.substring(0, cmd.length() - 2).trim());
            }
        }
        return out;
    }

    private static void saveConfig(File configFile, Config config) {
        try {
            FileWriter writer = new FileWriter(configFile);
            new GsonBuilder().setPrettyPrinting().create().toJson(config, writer);
            writer.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static List<String> getWhitelistedCommands() {
        return whitelistedCommands != null ? whitelistedCommands : new ArrayList<>(DEFAULT_COMMANDS);
    }

    // The whitelist plus the commands of every permission node the source has
    public static List<String> getCommandsFor(SharedSuggestionProvider source) {
        List<String> base = getWhitelistedCommands();
        if (permissionCommands.isEmpty()) return base;
        List<String> out = new ArrayList<>(base);
        permissionCommands.forEach((node, commands) -> {
            if (Permissions.check(source, node)) out.addAll(commands);
        });
        return out;
    }

    public static Set<String> getPermissionNodes() {
        return permissionCommands.keySet();
    }

    public static String getBlockedMessage() {
        return blockedMessage != null ? blockedMessage : DEFAULT_BLOCKED_MESSAGE;
    }

    public static void reload() {
        LOGGER.info("Reloading PandaCommandWhitelist configuration...");
        init();
        LOGGER.info("Configuration reloaded successfully. {} commands whitelisted.", whitelistedCommands.size());
    }
}