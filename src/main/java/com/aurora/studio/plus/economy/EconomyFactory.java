package com.aurora.studio.plus.economy;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.model.MoneyCurrency;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.RegisteredServiceProvider;
import net.milkbowl.vault.economy.Economy;

import java.util.Locale;

/**
 * 按配置与服务器环境组装货币注册表。
 */
public final class EconomyFactory {

    private EconomyFactory() {
    }

    public static EconomyRegistry create(AuroraPlusPlugin plugin) {
        FileConfiguration config = plugin.getConfig();
        String mode = config.getString("economy.provider", "AUTO").toUpperCase(Locale.ROOT);

        EconomyRegistry registry = new EconomyRegistry();
        registry.symbol(MoneyCurrency.VAULT, config.getString("economy.symbols.vault", "$"));
        registry.symbol(MoneyCurrency.POINTS, config.getString("economy.symbols.points", "点券"));
        registry.symbol(MoneyCurrency.INTERNAL, config.getString("economy.symbols.internal",
                plugin.configs().currencySymbol()));

        boolean wantVault = !"INTERNAL".equals(mode) && !"POINTS".equals(mode);
        boolean wantPoints = "POINTS".equals(mode) || "AUTO".equals(mode);
        boolean wantInternal = !"VAULT".equals(mode) && !"POINTS".equals(mode)
                && plugin.configs().internalEconomyEnabled();

        if (wantVault) {
            EconomyProvider vault = tryVault(plugin);
            if (vault != null) {
                registry.register(MoneyCurrency.VAULT, vault);
            }
        }
        if (wantPoints) {
            PointsEconomy points = PointsEconomy.create(plugin);
            if (points != null) {
                registry.register(MoneyCurrency.POINTS, points);
            }
        }
        if (wantInternal) {
            registry.register(MoneyCurrency.INTERNAL, new InternalEconomy(plugin));
        }

        if (registry.enabled().isEmpty()) {
            plugin.getLogger().severe("没有可用的经济系统，请安装 Vault / PlayerPoints，"
                    + "或在配置里启用内置经济。");
            return null;
        }

        registry.defaultCurrency(MoneyCurrency.byId(
                config.getString("economy.default-currency", "INTERNAL")));
        return registry;
    }

    private static EconomyProvider tryVault(AuroraPlusPlugin plugin) {
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) {
            return null;
        }
        try {
            RegisteredServiceProvider<Economy> registration =
                    Bukkit.getServicesManager().getRegistration(Economy.class);
            if (registration == null || registration.getProvider() == null) {
                return null;
            }
            return new VaultEconomy(registration.getProvider());
        } catch (Throwable throwable) {
            plugin.getLogger().warning("接入 Vault 失败：" + throwable.getMessage());
            return null;
        }
    }
}
