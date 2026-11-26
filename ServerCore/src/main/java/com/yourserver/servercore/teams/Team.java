package com.yourserver.servercore.teams;

import com.yourserver.servercore.util.SavedLocation;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** A player team. Members includes the owner. Officers can invite, kick and set the home. */
public class Team {

    private String name;
    private NamedTextColor color;
    private UUID owner;
    private final Set<UUID> members = ConcurrentHashMap.newKeySet();
    private final Set<UUID> officers = ConcurrentHashMap.newKeySet();
    private SavedLocation home;
    private boolean friendlyFire;
    private final long createdAt;

    public Team(String name, UUID owner, NamedTextColor color, boolean friendlyFire, long createdAt) {
        this.name = name;
        this.owner = owner;
        this.color = color;
        this.friendlyFire = friendlyFire;
        this.createdAt = createdAt;
        members.add(owner);
    }

    public String id() { return name.toLowerCase(); }
    public String name() { return name; }
    public void name(String name) { this.name = name; }
    public NamedTextColor color() { return color; }
    public void color(NamedTextColor color) { this.color = color; }
    public UUID owner() { return owner; }
    public void owner(UUID owner) { this.owner = owner; officers.remove(owner); members.add(owner); }
    public Set<UUID> members() { return members; }
    public Set<UUID> officers() { return officers; }
    public SavedLocation home() { return home; }
    public void home(SavedLocation home) { this.home = home; }
    public boolean friendlyFire() { return friendlyFire; }
    public void friendlyFire(boolean ff) { this.friendlyFire = ff; }
    public long createdAt() { return createdAt; }

    public boolean isOwner(UUID id) { return owner.equals(id); }
    public boolean isOfficer(UUID id) { return isOwner(id) || officers.contains(id); }

    /** The coloured [NAME] tag used in chat and the scoreboard. */
    public Component displayTag() {
        return Component.text(name, color);
    }
}
