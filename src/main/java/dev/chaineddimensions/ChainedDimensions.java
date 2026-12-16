package dev.chaineddimensions;

import com.mojang.logging.LogUtils;
import dev.chaineddimensions.chain.Chain;
import dev.chaineddimensions.command.ChainedDimensionsCommand;
import dev.chaineddimensions.event.AccessGuard;
import dev.chaineddimensions.guide.GuideEvents;
import dev.chaineddimensions.portal.Refunds;
import dev.chaineddimensions.portal.SealedPortals;
import dev.chaineddimensions.registry.ModRegistries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;

@Mod(ChainedDimensions.MODID)
public class ChainedDimensions {
    public static final String MODID = "chained_dimensions";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ChainedDimensions(IEventBus modBus, ModContainer container) {
        ModRegistries.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        modBus.addListener(GuideEvents::registerPayloads);

        IEventBus gameBus = NeoForge.EVENT_BUS;
        gameBus.addListener((ServerStartedEvent e) -> Chain.init(e.getServer()));
        gameBus.addListener((ServerStoppedEvent e) -> Chain.clear());
        gameBus.addListener((RegisterCommandsEvent e) -> ChainedDimensionsCommand.register(e.getDispatcher()));
        gameBus.addListener(AccessGuard::onTravel);
        gameBus.addListener(GuideEvents::onLogin);
        gameBus.addListener(GuideEvents::onDatapackSync);
        gameBus.addListener(SealedPortals::onEntityJoin);
        gameBus.addListener(Refunds::onRightClickBlock);
        gameBus.addListener(Refunds::onRightClickItem);
        gameBus.addListener(Refunds::onEntityInteract);
        gameBus.addListener(Refunds::onServerTick);
    }
}
