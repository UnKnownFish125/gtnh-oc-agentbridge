package com.agentbridge;

import java.io.File;
import java.util.UUID;

import net.minecraftforge.common.config.Configuration;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.agentbridge.http.BridgeHttpServer;
import com.agentbridge.oc.OCBridge;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.event.FMLServerStoppingEvent;

@Mod(
    modid = AgentBridge.MODID,
    name = AgentBridge.NAME,
    version = AgentBridge.VERSION,
    acceptableRemoteVersions = "*",
    dependencies = "required-after:OpenComputers")
public class AgentBridge {

    public static final String MODID = "agentbridge";
    public static final String NAME = "Agent Bridge";
    public static final String VERSION = "1.0.0";

    public static final Logger LOG = LogManager.getLogger(MODID);

    @Mod.Instance(MODID)
    public static AgentBridge instance;

    public static Configuration config;
    public static int port = 25800;
    public static String bind = "127.0.0.1";
    public static String token = "";

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        config = new Configuration(new File(event.getModConfigurationDirectory(), "agentbridge.cfg"));
        config.load();
        port = config.getInt("port", "http", 25800, 1024, 65535, "Local HTTP port for the agent bridge");
        bind = config.getString("bind", "http", "127.0.0.1", "Bind address for the agent bridge (127.0.0.1 = local only)");
        token = config.getString("token", "auth", "", "Access token (empty = generated on first start)");
        if (token == null || token.trim()
            .isEmpty()) {
            token = UUID.randomUUID()
                .toString()
                .replace("-", "");
            config.get("auth", "token", "")
                .set(token);
        }
        config.save();

        ModItems.init();
        ServerTasks.register();
        OCBridge.register();
        LOG.info("Agent Bridge loaded: {}:{} (token configured)", bind, port);
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        BridgeHttpServer.start();
    }

    @Mod.EventHandler
    public void serverStopping(FMLServerStoppingEvent event) {
        BridgeHttpServer.stop();
    }
}
