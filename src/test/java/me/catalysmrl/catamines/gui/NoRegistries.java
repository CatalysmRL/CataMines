package me.catalysmrl.catamines.gui;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Keyed;
import org.bukkit.Registry;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Proxy;

/** Empty registries for tests of classes that look something up when they load. */
public final class NoRegistries implements RegistryAccess {

    @Override
    @Deprecated
    public <T extends Keyed> @Nullable Registry<T> getRegistry(Class<T> type) {
        return empty();
    }

    @Override
    public <T extends Keyed> Registry<T> getRegistry(RegistryKey<T> registryKey) {
        return empty();
    }

    @SuppressWarnings("unchecked")
    private static <T extends Keyed> Registry<T> empty() {
        return (Registry<T>) Proxy.newProxyInstance(Registry.class.getClassLoader(), new Class<?>[] { Registry.class },
                (proxy, method, args) -> null);
    }
}
