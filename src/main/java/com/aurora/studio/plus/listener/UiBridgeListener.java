package com.aurora.studio.plus.listener;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.event.server.ServiceRegisterEvent;
import org.bukkit.event.server.ServiceUnregisterEvent;

/**
 * 监听外部界面插件注册/注销 UI 桥。
 *
 * <p>付费界面插件是在自己的 onEnable 里异步校验卡密之后才注册服务，
 * 所以只监听插件启用事件会漏掉，这里直接听 ServiceRegisterEvent。</p>
 */
public final class UiBridgeListener implements Listener {

    private final AuroraPlusPlugin plugin;

    public UiBridgeListener(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPluginEnable(PluginEnableEvent event) {
        plugin.refreshUiBridge();
    }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        plugin.refreshUiBridge();
    }

    @EventHandler
    public void onServiceRegister(ServiceRegisterEvent event) {
        if (isUiBridge(event.getProvider().getService())) {
            plugin.refreshUiBridge();
        }
    }

    @EventHandler
    public void onServiceUnregister(ServiceUnregisterEvent event) {
        if (isUiBridge(event.getProvider().getService())) {
            plugin.refreshUiBridge();
        }
    }

    private boolean isUiBridge(Class<?> service) {
        return service != null && "AuroraPlusUiBridge".equals(service.getSimpleName());
    }
}
