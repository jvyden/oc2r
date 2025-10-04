package li.cil.oc2.common.network;

import li.cil.oc2.common.config.Config;
import net.minecraft.util.Mth;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

public final class NetworkingThread extends Thread {
    private boolean running;

    private final Set<TickableNetworkDevice> devices = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Logger LOGGER = LogManager.getLogger();

    private static NetworkingThread INSTANCE;
    public static void initialize() {
        MinecraftForge.EVENT_BUS.register(NetworkingThread.class);

        NetworkingThread thread = new NetworkingThread();
        thread.setName("OC2 Networking Thread");
        INSTANCE = thread;

        thread.start();
    }

    @Override
    public void run() {
        this.running = true;

        long millis = Mth.floor(Config.networkTickIntervalMs);
        int nanos = (int)((Config.networkTickIntervalMs - millis) * 1_000_00.0);
        while (this.shouldRun()) {
            for (final TickableNetworkDevice device : devices) {
                device.networkTick();
            }

            try {
                Thread.sleep(millis, nanos);
            } catch (InterruptedException e) {
                break;
            }
        }
    }

    private boolean shouldRun() {
        if(Thread.interrupted())
            return false;

        return this.running;
    }

    public static void addDevice(final TickableNetworkDevice device) {
        INSTANCE.devices.add(device);
    }

    public static void removeDevice(final TickableNetworkDevice device) {
        boolean removed = INSTANCE.devices.remove(device);
        if(!removed)
            LOGGER.warn("failed to remove ticked network device from tracking set?");
    }

    @SubscribeEvent
    public void onServerStopping(final ServerStoppingEvent event) {
        this.running = false;
    }
}
