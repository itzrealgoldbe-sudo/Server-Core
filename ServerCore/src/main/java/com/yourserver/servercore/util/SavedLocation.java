package com.yourserver.servercore.util;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

/** A location stored by world name, so it survives worlds loading late or being unloaded. */
public record SavedLocation(String world, double x, double y, double z, float yaw, float pitch) {

    public static SavedLocation of(Location loc) {
        return new SavedLocation(loc.getWorld().getName(), loc.getX(), loc.getY(), loc.getZ(), loc.getYaw(), loc.getPitch());
    }

    /** @return the Bukkit location, or null if the world isn't loaded. */
    public Location toLocation() {
        World w = Bukkit.getWorld(world);
        return w == null ? null : new Location(w, x, y, z, yaw, pitch);
    }

    public void write(ConfigurationSection section) {
        section.set("world", world);
        section.set("x", x);
        section.set("y", y);
        section.set("z", z);
        section.set("yaw", (double) yaw);
        section.set("pitch", (double) pitch);
    }

    public static SavedLocation read(ConfigurationSection s) {
        if (s == null || s.getString("world") == null) return null;
        return new SavedLocation(s.getString("world"), s.getDouble("x"), s.getDouble("y"), s.getDouble("z"),
                (float) s.getDouble("yaw"), (float) s.getDouble("pitch"));
    }
}
