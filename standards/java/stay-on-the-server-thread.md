---
name: java-stay-on-the-server-thread
description: Use when code touches the world, an inventory or stored mail, or when a library calls back from its own thread.
---

# Change game state on the server thread only

World, inventory and mail changes run on the server thread. Minecraft's own classes are not safe to use from any other thread.

Geyser calls its event handlers from network threads. A handler there may read only data that was built for it: a concurrent collection or a `volatile` field. It never reaches into the world.

## Bad

```java
private final Map<UUID, CustomEntityDefinition> models = new HashMap<>();

private void spawn(ServerSpawnEntityEvent event) {
    var model = models.get(event.uuid());
```

Geyser reads the map from a network thread while the server thread adds and removes mailboxes. A plain `HashMap` can return wrong results or hang under that use.

## Good

```java
private final ConcurrentHashMap<UUID, CustomEntityDefinition> models =
        new ConcurrentHashMap<>();
private volatile boolean packLoaded;

private void spawn(ServerSpawnEntityEvent event) {
    var model = models.get(event.uuid());
```

The shared data is one concurrent map and two flags. Everything else in the mod stays on the server thread and needs no locking.

## Check

Review. State which thread calls the code in the type's Javadoc when it is not the server thread.
