package dev.multidim;

import com.mojang.logging.LogUtils;
import dev.multidim.chain.Chain;
import dev.multidim.command.MultidimCommand;
import dev.multidim.event.AccessGuard;
import dev.multidim.guide.GuideEvents;
import dev.multidim.portal.Refunds;
import dev.multidim.portal.SealedPortals;
import dev.multidim.registry.ModRegistries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;

@Mod(Multidim.MODID)
public class Multidim {
    public static final String MODID = "multidim";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Multidim(IEventBus modBus, ModContainer container) {
        ModRegistries.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        modBus.addListener(GuideEvents::registerPayloads);

        IEventBus gameBus = NeoForge.EVENT_BUS;
        gameBus.addListener((ServerStartedEvent e) -> Chain.init(e.getServer()));
        gameBus.addListener((ServerStoppedEvent e) -> Chain.clear());
        gameBus.addListener((RegisterCommandsEvent e) -> MultidimCommand.register(e.getDispatcher()));
        gameBus.addListener(AccessGuard::onTravel);
        gameBus.addListener(GuideEvents::onLogin);
        gameBus.addListener(GuideEvents::onDatapackSync);
        gameBus.addListener(GuideEvents::onChangedDimension);
        gameBus.addListener(GuideEvents::onPlayerTick);
        gameBus.addListener(SealedPortals::onEntityJoin);
        gameBus.addListener(Refunds::onRightClickBlock);
        gameBus.addListener(Refunds::onRightClickItem);
        gameBus.addListener(Refunds::onEntityInteract);
        gameBus.addListener(Refunds::onServerTick);
    }
}
