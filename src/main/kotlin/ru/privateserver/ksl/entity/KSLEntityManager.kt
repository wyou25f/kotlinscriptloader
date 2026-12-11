package ru.privateserver.ksl

import ru.privateserver.ksl.entity.KSLScopedRegistration

import org.bukkit.scheduler.BukkitTask
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.entity.EntityRemoveEvent
import org.bukkit.event.world.EntitiesLoadEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class KSLEntityManager(private val plugin: KotlinScriptLoaderPlugin) : Listener {

    // Detach these registrations when an entity/task ends, not only on script unload.
    private class Hook<T>(val scriptName: String, val callback: T) {
        @Volatile var registration: KSLScopedRegistration? = null
        fun release() { registration?.close(); registration = null }
    }

    private class DropSpec(val scriptName: String, val items: List<ItemStack>, val exp: Int?, val keepDefault: Boolean) {
        @Volatile var registration: KSLScopedRegistration? = null
        fun release() { registration?.close(); registration = null }
    }

    private val ownerKey = NamespacedKey(plugin, "ksl_owner")
    private val ephemeralKey = NamespacedKey(plugin, "ksl_ephemeral")

    private val entitiesByScript = ConcurrentHashMap<String, MutableSet<UUID>>()
    private val removeOnReload = ConcurrentHashMap<UUID, Boolean>()
    private val spawnRegistrations = ConcurrentHashMap<UUID, KSLScopedRegistration>()

    private val deathHooks = ConcurrentHashMap<UUID, Hook<(LivingEntity, Player?) -> Unit>>()
    private val damagedHooks = ConcurrentHashMap<UUID, Hook<(LivingEntity, EntityDamageEvent) -> Unit>>()
    private val attackHooks = ConcurrentHashMap<UUID, Hook<(LivingEntity, EntityDamageByEntityEvent) -> Unit>>()
    private val dropSpecs = ConcurrentHashMap<UUID, DropSpec>()
    private val tickTasks = ConcurrentHashMap<UUID, MutableSet<Hook<BukkitTask>>>()

    fun register() {
        Bukkit.getPluginManager().registerEvents(this, plugin)
    }

    fun scriptNames(): Set<String> = entitiesByScript.keys +
        deathHooks.values.map { it.scriptName } +
        damagedHooks.values.map { it.scriptName } +
        attackHooks.values.map { it.scriptName } +
        dropSpecs.values.map { it.scriptName } +
        tickTasks.values.flatMap { tasks -> tasks.map { it.scriptName } }

    fun trackSpawn(scriptName: String, entity: LivingEntity, removeEntityOnReload: Boolean) =
        trackSpawn(scriptName, entity, removeEntityOnReload, plugin.scriptRuntimeScope(scriptName))

    fun trackSpawn(
        scriptName: String,
        entity: LivingEntity,
        removeEntityOnReload: Boolean,
        ownerScope: ru.privateserver.ksl.rt.KSLRuntimeScope
    ) {
        val pdc = entity.persistentDataContainer
        pdc.set(ownerKey, PersistentDataType.STRING, scriptName)
        // Survives restarts, unlike the in-memory index; lets onEntitiesLoad spot husks left behind.
        if (removeEntityOnReload) pdc.set(ephemeralKey, PersistentDataType.BYTE, 1.toByte())
        entitiesByScript.computeIfAbsent(scriptName) { ConcurrentHashMap.newKeySet() }.add(entity.uniqueId)
        removeOnReload[entity.uniqueId] = removeEntityOnReload
        try {
            val registration = KSLScopedRegistration.bind(ownerScope) {
                releaseSpawn(scriptName, entity.uniqueId, removeEntityOnReload)
            }
            spawnRegistrations[entity.uniqueId] = registration
            // Scope closure may race with publishing the registration into the index.
            if (ownerScope.isClosed && spawnRegistrations.remove(entity.uniqueId, registration)) {
                registration.close()
            }
        } catch (error: IllegalStateException) {
            releaseSpawn(scriptName, entity.uniqueId, removeEntityOnReload)
            // The scope rejected this newly-created entity. Even removeOnReload=false
            // must not leave an unowned spawn behind when registration never succeeded.
            runCatching { entity.remove() }.onFailure(error::addSuppressed)
            throw error
        }
    }

    private fun releaseSpawn(scriptName: String, entityId: UUID, removeEntityOnReload: Boolean) {
        spawnRegistrations.remove(entityId)?.close()
        var wasTracked = false
        entitiesByScript.computeIfPresent(scriptName) { _, ids ->
            wasTracked = ids.remove(entityId)
            if (ids.isEmpty()) null else ids
        }
        if (!wasTracked) return

        val shouldRemove = removeOnReload.remove(entityId) ?: removeEntityOnReload
        dropHooks(entityId)
        if (!shouldRemove) return

        val removeEntity = Runnable {
            runCatching { Bukkit.getEntity(entityId)?.remove() }
                .onFailure {
                    plugin.logger.warning(
                        "[$scriptName] ${KSLError.ENTITY_CLEANUP_FAILED.tag} Не удалось убрать сущность $entityId при закрытии generation: ${it.message}"
                    )
                }
        }
        if (Bukkit.isPrimaryThread()) {
            removeEntity.run()
        } else {
            runCatching { Bukkit.getScheduler().runTask(plugin, removeEntity) }
                .onFailure {
                    plugin.logger.warning(
                        "[$scriptName] ${KSLError.ENTITY_CLEANUP_FAILED.tag} Не удалось запланировать удаление сущности $entityId: ${it.message}"
                    )
                }
        }
    }

    // Used when spawning fails half-way: the entity is being removed, so nothing should reference it.
    fun forget(scriptName: String, entity: LivingEntity) {
        val uuid = entity.uniqueId
        entitiesByScript.computeIfPresent(scriptName) { _, ids ->
            ids.remove(uuid)
            if (ids.isEmpty()) null else ids
        }
        removeOnReload.remove(uuid)
        spawnRegistrations.remove(uuid)?.close()
        dropHooks(uuid)
    }

    private fun dropHooks(uuid: UUID) {
        deathHooks.remove(uuid)?.release()
        damagedHooks.remove(uuid)?.release()
        attackHooks.remove(uuid)?.release()
        dropSpecs.remove(uuid)?.release()
    }

    // PDC data can be changed by other plugins. Never leave a UUID indexed forever
    // merely because its owner tag disappeared before the entity was removed.
    private fun untrackEntity(uuid: UUID, owner: String?) {
        var removedFromOwner = false
        if (owner != null) {
            entitiesByScript.computeIfPresent(owner) { _, ids ->
                removedFromOwner = ids.remove(uuid)
                if (ids.isEmpty()) null else ids
            }
        }
        if (removedFromOwner) return

        // The tag may have been overwritten, so fall back to the index itself.
        entitiesByScript.entries.removeIf { entry ->
            entry.value.remove(uuid)
            entry.value.isEmpty()
        }
    }

    fun trackTickTask(scriptName: String, entityId: UUID, task: BukkitTask) =
        trackTickTask(scriptName, entityId, task, plugin.scriptRuntimeScope(scriptName))

    fun trackTickTask(
        scriptName: String,
        entityId: UUID,
        task: BukkitTask,
        ownerScope: ru.privateserver.ksl.rt.KSLRuntimeScope
    ) {
        val tracked = Hook(scriptName, task)
        tickTasks.computeIfAbsent(entityId) { ConcurrentHashMap.newKeySet() }.add(tracked)
        try {
            tracked.registration = KSLScopedRegistration.bind(ownerScope) {
                tickTasks.computeIfPresent(entityId) { _, tasks ->
                    tasks.remove(tracked)
                    if (tasks.isEmpty()) null else tasks
                }
            }
        } catch (error: IllegalStateException) {
            tickTasks.computeIfPresent(entityId) { _, tasks ->
                tasks.remove(tracked)
                if (tasks.isEmpty()) null else tasks
            }
            throw error
        }
    }

    fun untrackTickTask(scriptName: String, entityId: UUID, taskId: Int) {
        val removed = mutableListOf<Hook<BukkitTask>>()
        tickTasks.computeIfPresent(entityId) { _, tasks ->
            tasks.removeIf { tracked ->
                (tracked.scriptName == scriptName && tracked.callback.taskId == taskId).also {
                    if (it) removed += tracked
                }
            }
            if (tasks.isEmpty()) null else tasks
        }
        removed.forEach { it.release() }
    }

    private fun cancelTickTasks(entityId: UUID) {
        tickTasks.remove(entityId)?.forEach { tracked ->
            tracked.callback.cancel()
            plugin.untrackTask(tracked.scriptName, tracked.callback.taskId)
            tracked.release()
        }
    }

    fun setDeathCallback(scriptName: String, entity: LivingEntity, callback: (LivingEntity, Player?) -> Unit) =
        setDeathCallback(scriptName, entity, callback, plugin.scriptRuntimeScope(scriptName))

    fun setDeathCallback(
        scriptName: String,
        entity: LivingEntity,
        callback: (LivingEntity, Player?) -> Unit,
        ownerScope: ru.privateserver.ksl.rt.KSLRuntimeScope
    ) {
        val uuid = entity.uniqueId
        val hook = Hook(scriptName, callback)
        deathHooks.put(uuid, hook)?.release()
        hook.registration = KSLScopedRegistration.bind(ownerScope) { deathHooks.remove(uuid, hook) }
    }

    fun setDamagedCallback(scriptName: String, entity: LivingEntity, callback: (LivingEntity, EntityDamageEvent) -> Unit) =
        setDamagedCallback(scriptName, entity, callback, plugin.scriptRuntimeScope(scriptName))

    fun setDamagedCallback(
        scriptName: String,
        entity: LivingEntity,
        callback: (LivingEntity, EntityDamageEvent) -> Unit,
        ownerScope: ru.privateserver.ksl.rt.KSLRuntimeScope
    ) {
        val uuid = entity.uniqueId
        val hook = Hook(scriptName, callback)
        damagedHooks.put(uuid, hook)?.release()
        hook.registration = KSLScopedRegistration.bind(ownerScope) { damagedHooks.remove(uuid, hook) }
    }

    fun setAttackCallback(scriptName: String, entity: LivingEntity, callback: (LivingEntity, EntityDamageByEntityEvent) -> Unit) =
        setAttackCallback(scriptName, entity, callback, plugin.scriptRuntimeScope(scriptName))

    fun setAttackCallback(
        scriptName: String,
        entity: LivingEntity,
        callback: (LivingEntity, EntityDamageByEntityEvent) -> Unit,
        ownerScope: ru.privateserver.ksl.rt.KSLRuntimeScope
    ) {
        val uuid = entity.uniqueId
        val hook = Hook(scriptName, callback)
        attackHooks.put(uuid, hook)?.release()
        hook.registration = KSLScopedRegistration.bind(ownerScope) { attackHooks.remove(uuid, hook) }
    }

    fun setDrops(scriptName: String, entity: LivingEntity, items: List<ItemStack>, exp: Int?, keepDefault: Boolean) =
        setDrops(scriptName, entity, items, exp, keepDefault, plugin.scriptRuntimeScope(scriptName))

    fun setDrops(
        scriptName: String,
        entity: LivingEntity,
        items: List<ItemStack>,
        exp: Int?,
        keepDefault: Boolean,
        ownerScope: ru.privateserver.ksl.rt.KSLRuntimeScope
    ) {
        val uuid = entity.uniqueId
        val spec = DropSpec(scriptName, items.map { it.clone() }, exp, keepDefault)
        dropSpecs.put(uuid, spec)?.release()
        spec.registration = KSLScopedRegistration.bind(ownerScope) { dropSpecs.remove(uuid, spec) }
    }

    fun ownerOf(entity: LivingEntity): String? =
        entity.persistentDataContainer.get(ownerKey, PersistentDataType.STRING)

    private inline fun runHook(scriptName: String, where: String, block: () -> Unit) {
        try {
            block()
        } catch (ex: Throwable) {
            KSLErrors.log(plugin, scriptName, where, ex, KSLError.ENTITY_HOOK_FAILED)
        }
    }

    // Death, damage and removal events fire for every entity on the server; with no scripted mobs they should cost nothing.
    private fun hooksIdle(): Boolean =
        deathHooks.isEmpty() && damagedHooks.isEmpty() && attackHooks.isEmpty() && dropSpecs.isEmpty() && tickTasks.isEmpty()

    @EventHandler
    fun onDeath(event: EntityDeathEvent) {
        val uuid = event.entity.uniqueId
        val owner = ownerOf(event.entity)
        val tracked = (owner != null && entitiesByScript[owner]?.contains(uuid) == true) ||
            removeOnReload.containsKey(uuid)
        if (hooksIdle() && !tracked) return
        dropSpecs.remove(uuid)?.let { spec ->
            try {
                if (!spec.keepDefault) event.drops.clear()
                event.drops.addAll(spec.items.map { it.clone() })
                spec.exp?.let { event.droppedExp = it }
            } finally {
                spec.release()
            }
        }
        // The mob is gone after this event; its damage hooks would only be dead weight.
        damagedHooks.remove(uuid)?.release()
        attackHooks.remove(uuid)?.release()
        val hook = deathHooks.remove(uuid)?.also { it.release() }
        // Death is terminal for a scripted living entity. Release its in-memory ownership
        // immediately instead of relying on a later EntityRemoveEvent ordering.
        removeOnReload.remove(uuid)
        spawnRegistrations.remove(uuid)?.close()
        cancelTickTasks(uuid)
        untrackEntity(uuid, owner)
        hook?.let { runHook(it.scriptName, "entity onDeath") { it.callback(event.entity, event.entity.killer) } }
    }

    @EventHandler(ignoreCancelled = true)
    fun onDamaged(event: EntityDamageEvent) {
        if (damagedHooks.isEmpty()) return
        val entity = event.entity as? LivingEntity ?: return
        val hook = damagedHooks[entity.uniqueId] ?: return
        runHook(hook.scriptName, "entity onDamaged") { hook.callback(entity, event) }
    }

    @EventHandler(ignoreCancelled = true)
    fun onAttack(event: EntityDamageByEntityEvent) {
        if (attackHooks.isEmpty()) return
        val attacker = event.damager as? LivingEntity ?: return
        val hook = attackHooks[attacker.uniqueId] ?: return
        runHook(hook.scriptName, "entity onAttack") { hook.callback(attacker, event) }
    }

    // Catches every removal cause (death, /kill, distance despawn, other plugins), not only script unload.
    // Without it the maps would grow forever on a server where mobs spawn and die naturally.
    // NOTE: never touch the entity itself (no .remove()) in here; Paper can throw
    // ConcurrentModificationException if removal happens while the world is iterating its entities.
    @EventHandler
    fun onRemove(event: EntityRemoveEvent) {
        if (hooksIdle() && entitiesByScript.isEmpty() && removeOnReload.isEmpty()) return
        val entity = event.entity as? LivingEntity ?: return
        // UNLOAD is not a despawn: the entity may be saved with its chunk and reloaded later.
        // isPersistent controls despawning, not whether a chunk-unloaded entity is saved.
        if (event.cause == EntityRemoveEvent.Cause.UNLOAD) return
        val uuid = entity.uniqueId
        // Hooks can exist for entities we never spawned, so this must not depend on the owner tag.
        dropHooks(uuid)
        removeOnReload.remove(uuid)
        spawnRegistrations.remove(uuid)?.close()
        cancelTickTasks(uuid)
        untrackEntity(uuid, ownerOf(entity))
    }

    // Saved entities outlive the in-memory index (restart, script unloaded while the chunk was unloaded).
    // An ephemeral one that nobody tracks has lost its script behavior; drop it instead of leaving an inert mob.
    @EventHandler
    fun onEntitiesLoad(event: EntitiesLoadEvent) {
        if (!plugin.isEnabled) return
        // Only living entities are ever spawned by scripts; reading the PDC of items and armor stands in every loaded chunk is wasted work.
        val orphans = event.entities.filter { entity ->
            if (entity !is LivingEntity) return@filter false
            val pdc = entity.persistentDataContainer
            val owner = pdc.get(ownerKey, PersistentDataType.STRING) ?: return@filter false
            pdc.has(ephemeralKey, PersistentDataType.BYTE) && entitiesByScript[owner]?.contains(entity.uniqueId) != true
        }
        if (orphans.isEmpty()) return
        // Removal is deferred: the entities are still being added to the world inside this event.
        Bukkit.getScheduler().runTask(plugin, Runnable { orphans.forEach { if (it.isValid) it.remove() } })
    }

    private fun <T> removeHooksForScript(
        hooks: ConcurrentHashMap<UUID, Hook<T>>,
        scriptName: String
    ) {
        hooks.entries.toList().forEach { (uuid, hook) ->
            if (hook.scriptName == scriptName && hooks.remove(uuid, hook)) hook.release()
        }
    }

    fun cleanupForScript(scriptName: String) {
        tickTasks.entries.toList().forEach { (uuid, tasks) ->
            tasks.filter { it.scriptName == scriptName }.forEach { tracked ->
                tracked.callback.cancel()
                plugin.untrackTask(scriptName, tracked.callback.taskId)
                untrackTickTask(scriptName, uuid, tracked.callback.taskId)
            }
        }
        removeHooksForScript(deathHooks, scriptName)
        removeHooksForScript(damagedHooks, scriptName)
        removeHooksForScript(attackHooks, scriptName)
        dropSpecs.entries.toList().forEach { (uuid, spec) ->
            if (spec.scriptName == scriptName && dropSpecs.remove(uuid, spec)) spec.release()
        }
        val ids = entitiesByScript.remove(scriptName) ?: return
        ids.forEach { uuid ->
            spawnRegistrations.remove(uuid)?.close()
            cancelTickTasks(uuid)
            val shouldRemove = removeOnReload.remove(uuid) ?: true
            if (shouldRemove) {
                runCatching { Bukkit.getEntity(uuid)?.remove() }
                    .onFailure { plugin.logger.warning("[$scriptName] ${KSLError.ENTITY_CLEANUP_FAILED.tag} Не удалось убрать сущность $uuid при выгрузке: ${it.message}") }
            }
        }
    }
}
