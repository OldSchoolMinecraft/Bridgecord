package net.oldschoolminecraft.bcord.event;

import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityListener;

/**
 * Bukkit casts ENTITY_* listeners to EntityListener, which BridgecordHandler can't be
 * because it already extends PlayerListener. This passes entity events on to it.
 */
public class BukkitEntityHandler extends EntityListener
{
    private final BridgecordHandler handler;

    public BukkitEntityHandler(BridgecordHandler handler)
    {
        this.handler = handler;
    }

    public void onEntityDeath(EntityDeathEvent event)
    {
        handler.onEntityDeath(event);
    }
}
