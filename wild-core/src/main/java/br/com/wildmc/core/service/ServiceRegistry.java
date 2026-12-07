package br.com.wildmc.core.service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ServiceRegistry {
  private final Map<Class<?>, Object> services = new ConcurrentHashMap<>();

  public <T> void register(Class<T> type, T service) {
    services.put(type, service);
  }

  public <T> T get(Class<T> type) {
    Object service = services.get(type);
    if (service == null) {
      throw new IllegalStateException("Serviço não registrado: " + type.getName());
    }
    return type.cast(service);
  }
}
