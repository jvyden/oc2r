package li.cil.oc2.common.network;

import com.mojang.logging.LogUtils;
import li.cil.oc2.common.bus.device.vm.item.NetworkTunnelDevice;
import li.cil.oc2.common.config.Config;
import net.minecraft.CrashReport;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public final class NetworkingThread extends Thread {
    private boolean running;

    private final Set<TickableNetworkDevice> devices = Collections.newSetFromMap(new WeakHashMap<>());
    private final ReadWriteLock devicesLock = new ReentrantReadWriteLock();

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
            try {
                this.devicesLock.readLock().lock();
                for (final TickableNetworkDevice device : devices) {
                    device.networkTick();
                }
                this.devicesLock.readLock().unlock();

                try {
                    Thread.sleep(millis, nanos);
                } catch (InterruptedException e) {
                    break;
                }
            }
            catch(Exception e) {
                LOGGER.error("Unhandled networking exception", e);
                CrashReport crashreport = Minecraft.getInstance().fillReport(new CrashReport("Unhandled networking exception", e));
                Minecraft.getInstance().emergencySave();
                Minecraft.crash(crashreport);
            }
        }
    }

    private boolean shouldRun() {
        if(Thread.interrupted())
            return false;

        return this.running;
    }

    public static void addDevice(final TickableNetworkDevice device) {
        INSTANCE.devicesLock.writeLock().lock();
        INSTANCE.devices.add(device);
        INSTANCE.devicesLock.writeLock().unlock();
    }

    public static void removeDevice(final TickableNetworkDevice device) {
        INSTANCE.devicesLock.writeLock().lock();
        boolean removed = INSTANCE.devices.remove(device);
        INSTANCE.devicesLock.writeLock().unlock();
        if(!removed)
            LOGGER.warn("failed to remove ticked network device from tracking set?");
    }

    @SubscribeEvent
    public void onServerStopping(final ServerStoppingEvent event) {
        this.running = false;
    }
}
