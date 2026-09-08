package net.frozenorb.potpvp.replay.protocol.nms.v1_7_R4;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

/** Mappings verified against lib/server.jar (Hylist v1_7_R4); never search by field order. */
final class PacketFields {
    private static final Map<String, Field> FIELDS = new java.util.concurrent.ConcurrentHashMap<>();
    private PacketFields() { }
    static Field field(Class<?> type, String name) {
        String key = type.getName() + "." + name;
        Field field = FIELDS.get(key);
        if (field == null) {
            try {
                field = type.getDeclaredField(name);
                field.setAccessible(true);
                FIELDS.put(key, field);
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException("Unsupported replay protocol mapping: " + key, ex);
            }
        }
        return field;
    }
    static void set(Object packet, String name, Object value) {
        try { field(packet.getClass(), name).set(packet, value); }
        catch (IllegalAccessException ex) { throw new IllegalStateException(ex); }
    }
    static Object get(Object packet, String name) {
        try { return field(packet.getClass(), name).get(packet); }
        catch (IllegalAccessException ex) { throw new IllegalStateException(ex); }
    }
}
