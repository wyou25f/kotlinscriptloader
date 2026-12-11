package ru.privateserver.ksl.nbt

import de.tr7zw.changeme.nbtapi.NBT
import de.tr7zw.changeme.nbtapi.iface.ReadableNBT
import de.tr7zw.changeme.nbtapi.iface.ReadableNBTList
import de.tr7zw.changeme.nbtapi.iface.ReadWriteNBT
import org.bukkit.inventory.ItemStack
import java.util.ArrayList
import java.util.UUID

/** Read-only view over an NBT compound. Values are copied out; the view is valid only inside its callback. */
open class KSLNBTView internal constructor(protected val handle: ReadableNBT) {
    fun keys(): Set<String> = handle.getKeys()
    fun has(key: String): Boolean = handle.hasTag(key)
    fun type(key: String): String? = handle.getType(key)?.getName()

    // These Item-NBT-API getters already return null for absent or incompatible values.
    // Avoid a separate hasTag lookup on these nullable types.
    fun string(key: String): String? = handle.getString(key)
    fun uuid(key: String): UUID? = handle.getUUID(key)
    fun itemStack(key: String): ItemStack? = handle.getItemStack(key)
    fun itemStackArray(key: String): Array<ItemStack>? = handle.getItemStackArray(key)

    fun byteArray(key: String): ByteArray? = handle.getByteArray(key)
    fun intArray(key: String): IntArray? = handle.getIntArray(key)
    fun longArray(key: String): LongArray? = handle.getLongArray(key)

    // Primitive getters return fallback values for missing keys, so preserve KSL's nullable API.
    fun byte(key: String): Byte? = if (has(key)) handle.getByte(key) else null
    fun short(key: String): Short? = if (has(key)) handle.getShort(key) else null
    fun int(key: String): Int? = if (has(key)) handle.getInteger(key) else null
    fun long(key: String): Long? = if (has(key)) handle.getLong(key) else null
    fun float(key: String): Float? = if (has(key)) handle.getFloat(key) else null
    fun double(key: String): Double? = if (has(key)) handle.getDouble(key) else null
    fun boolean(key: String): Boolean? = if (has(key)) handle.getBoolean(key) else null

    fun stringList(key: String): List<String> = copyList(handle.getStringList(key))
    fun intList(key: String): List<Int> = copyList(handle.getIntegerList(key))
    fun intArrayList(key: String): List<IntArray> = copyList(handle.getIntArrayList(key))
    fun longList(key: String): List<Long> = copyList(handle.getLongList(key))
    fun floatList(key: String): List<Float> = copyList(handle.getFloatList(key))
    fun doubleList(key: String): List<Double> = copyList(handle.getDoubleList(key))
    fun uuidList(key: String): List<UUID> = copyList(handle.getUUIDList(key))
    fun compoundList(key: String): List<KSLNBTView> {
        val source = handle.getCompoundList(key)
        val size = source.size()
        if (size == 0) return emptyList()
        val result = ArrayList<KSLNBTView>(size)
        for (index in 0 until size) result.add(KSLNBTView(source[index]))
        return result
    }

    fun compound(key: String): KSLNBTView? = handle.getCompound(key)?.let(::KSLNBTView)

    /**
     * Resolves a leaf without allocating an intermediate KSLNBTView or Pair.
     * The inline callback keeps each typed accessor as a direct traversal path.
     */
    private inline fun <T> atPath(path: String, read: (ReadableNBT, String) -> T): T? {
        val segments = KSLNBTPathPolicy.parse(path)
        var current = handle
        for (index in 0 until segments.lastIndex) {
            current = current.getCompound(segments[index]) ?: return null
        }
        return read(current, segments.last())
    }

    fun stringAt(path: String): String? = atPath(path) { parent, key -> parent.getString(key) }
    fun intAt(path: String): Int? = atPath(path) { parent, key ->
        if (parent.hasTag(key)) parent.getInteger(key) else null
    }
    fun longAt(path: String): Long? = atPath(path) { parent, key ->
        if (parent.hasTag(key)) parent.getLong(key) else null
    }
    fun doubleAt(path: String): Double? = atPath(path) { parent, key ->
        if (parent.hasTag(key)) parent.getDouble(key) else null
    }
    fun booleanAt(path: String): Boolean? = atPath(path) { parent, key ->
        if (parent.hasTag(key)) parent.getBoolean(key) else null
    }
    fun byteAt(path: String): Byte? = atPath(path) { parent, key ->
        if (parent.hasTag(key)) parent.getByte(key) else null
    }
    fun shortAt(path: String): Short? = atPath(path) { parent, key ->
        if (parent.hasTag(key)) parent.getShort(key) else null
    }
    fun floatAt(path: String): Float? = atPath(path) { parent, key ->
        if (parent.hasTag(key)) parent.getFloat(key) else null
    }
    fun uuidAt(path: String): UUID? = atPath(path) { parent, key -> parent.getUUID(key) }
    fun byteArrayAt(path: String): ByteArray? = atPath(path) { parent, key -> parent.getByteArray(key) }
    fun intArrayAt(path: String): IntArray? = atPath(path) { parent, key -> parent.getIntArray(key) }
    fun longArrayAt(path: String): LongArray? = atPath(path) { parent, key -> parent.getLongArray(key) }
    fun itemStackAt(path: String): ItemStack? = atPath(path) { parent, key -> parent.getItemStack(key) }
    fun itemStackArrayAt(path: String): Array<ItemStack>? = atPath(path) { parent, key -> parent.getItemStackArray(key) }
    fun hasAt(path: String): Boolean = atPath(path) { parent, key -> parent.hasTag(key) } ?: false
    fun typeAt(path: String): String? = atPath(path) { parent, key ->
        if (parent.hasTag(key)) parent.getType(key)?.getName() else null
    }

    fun compoundAt(path: String): KSLNBTView? {
        val segments = KSLNBTPathPolicy.parse(path)
        var current = handle
        for (segment in segments) {
            current = current.getCompound(segment) ?: return null
        }
        return KSLNBTView(current)
    }

    /** Creates a new wrapper over the same detached read-only handle. */
    internal fun asReadOnlyView(): KSLNBTView = KSLNBTView(handle)

    fun snbt(): String = handle.toString()
    override fun toString(): String = snbt()
}

/** Copies an NBT list into a correctly sized snapshot without iterator growth allocations. */
private fun <T> copyList(source: ReadableNBTList<T>): List<T> {
    val size = source.size()
    if (size == 0) return emptyList()
    val result = ArrayList<T>(size)
    for (index in 0 until size) result.add(source[index])
    return result
}

/** Mutable NBT compound exposed to KSL scripts. */
class KSLNBTCompound internal constructor(private val writable: ReadWriteNBT) : KSLNBTView(writable) {
    private fun setAt(path: String, action: (KSLNBTCompound, String) -> Unit) {
        val segments = KSLNBTPathPolicy.parse(path)
        var parent = writable
        for (index in 0 until segments.lastIndex) {
            parent = parent.getOrCreateCompound(segments[index])
        }
        action(KSLNBTCompound(parent), segments.last())
    }

    fun getOrCreateCompoundAt(path: String): KSLNBTCompound {
        val segments = KSLNBTPathPolicy.parse(path)
        var current = writable
        for (segment in segments) {
            current = current.getOrCreateCompound(segment)
        }
        return KSLNBTCompound(current)
    }

    fun setStringAt(path: String, value: String) = setAt(path) { parent, key -> parent.setString(key, value) }
    fun setIntAt(path: String, value: Int) = setAt(path) { parent, key -> parent.setInt(key, value) }
    fun setLongAt(path: String, value: Long) = setAt(path) { parent, key -> parent.setLong(key, value) }
    fun setDoubleAt(path: String, value: Double) = setAt(path) { parent, key -> parent.setDouble(key, value) }
    fun setBooleanAt(path: String, value: Boolean) = setAt(path) { parent, key -> parent.setBoolean(key, value) }
    fun setByteAt(path: String, value: Byte) = setAt(path) { parent, key -> parent.setByte(key, value) }
    fun setShortAt(path: String, value: Short) = setAt(path) { parent, key -> parent.setShort(key, value) }
    fun setFloatAt(path: String, value: Float) = setAt(path) { parent, key -> parent.setFloat(key, value) }
    fun setUuidAt(path: String, value: UUID) = setAt(path) { parent, key -> parent.setUuid(key, value) }
    fun setByteArrayAt(path: String, value: ByteArray) = setAt(path) { parent, key -> parent.setByteArray(key, value) }
    fun setIntArrayAt(path: String, value: IntArray) = setAt(path) { parent, key -> parent.setIntArray(key, value) }
    fun setLongArrayAt(path: String, value: LongArray) = setAt(path) { parent, key -> parent.setLongArray(key, value) }
    fun setItemStackAt(path: String, value: ItemStack) = setAt(path) { parent, key -> parent.setItemStack(key, value) }
    fun setItemStackArrayAt(path: String, value: Array<ItemStack>) =
        setAt(path) { parent, key -> parent.setItemStackArray(key, value) }

    fun setString(key: String, value: String) = writable.setString(key, value)
    fun setByte(key: String, value: Byte) = writable.setByte(key, value)
    fun setShort(key: String, value: Short) = writable.setShort(key, value)
    fun setInt(key: String, value: Int) = writable.setInteger(key, value)
    fun setLong(key: String, value: Long) = writable.setLong(key, value)
    fun setFloat(key: String, value: Float) = writable.setFloat(key, value)
    fun setDouble(key: String, value: Double) = writable.setDouble(key, value)
    fun setBoolean(key: String, value: Boolean) = writable.setBoolean(key, value)
    fun setUuid(key: String, value: UUID) = writable.setUUID(key, value)
    fun setItemStack(key: String, value: ItemStack) = writable.setItemStack(key, value)
    fun setItemStackArray(key: String, value: Array<ItemStack>) = writable.setItemStackArray(key, value)

    fun setByteArray(key: String, value: ByteArray) = writable.setByteArray(key, value)
    fun setIntArray(key: String, value: IntArray) = writable.setIntArray(key, value)
    fun setLongArray(key: String, value: LongArray) = writable.setLongArray(key, value)

    // Snapshot the complete source before clearing the destination. Iteration may be lazy
    // or throw; a failed snapshot must never leave an existing NBT list partially erased.
    private fun <T> replaceList(values: Iterable<T>, clear: () -> Unit, add: (T) -> Unit) {
        val snapshot = values.toList()
        clear()
        for (value in snapshot) add(value)
    }

    fun setStringList(key: String, values: Iterable<String>) {
        val target = writable.getStringList(key)
        replaceList(values, target::clear, target::add)
    }
    fun setIntList(key: String, values: Iterable<Int>) {
        val target = writable.getIntegerList(key)
        replaceList(values, target::clear, target::add)
    }
    fun setIntArrayList(key: String, values: Iterable<IntArray>) {
        val target = writable.getIntArrayList(key)
        replaceList(values, target::clear, target::add)
    }
    fun setLongList(key: String, values: Iterable<Long>) {
        val target = writable.getLongList(key)
        replaceList(values, target::clear, target::add)
    }
    fun setFloatList(key: String, values: Iterable<Float>) {
        val target = writable.getFloatList(key)
        replaceList(values, target::clear, target::add)
    }
    fun setDoubleList(key: String, values: Iterable<Double>) {
        val target = writable.getDoubleList(key)
        replaceList(values, target::clear, target::add)
    }
    fun setUuidList(key: String, values: Iterable<UUID>) {
        val target = writable.getUUIDList(key)
        replaceList(values, target::clear, target::add)
    }

    fun addCompoundToList(key: String, block: KSLNBTCompound.() -> Unit) {
        KSLNBTCompound(writable.getCompoundList(key).addCompound()).block()
    }
    fun removeCompoundFromList(key: String, index: Int): Boolean {
        val target = writable.getCompoundList(key)
        if (index !in 0 until target.size()) return false
        target.remove(index)
        return true
    }

    fun remove(key: String): Boolean {
        if (!writable.hasTag(key)) return false
        writable.removeKey(key)
        return true
    }

    /** Removes a nested leaf. Missing parents or leaves return false without creating compounds. */
    fun removeAt(path: String): Boolean {
        val segments = KSLNBTPathPolicy.parse(path)
        var parent: ReadWriteNBT = writable
        for (index in 0 until segments.lastIndex) {
            parent = parent.getCompound(segments[index]) ?: return false
        }
        val key = segments.last()
        if (!parent.hasTag(key)) return false
        parent.removeKey(key)
        return true
    }

    fun getOrCreateCompound(key: String): KSLNBTCompound = KSLNBTCompound(writable.getOrCreateCompound(key))
    fun merge(snbt: String) = mergeValidated(snbt, KSLNBTLimits.DEFAULT)

    internal fun mergeValidated(snbt: String, limits: KSLNBTLimits) {
        KSLNBTSnbtPolicy.validate(snbt, limits)
        writable.mergeCompound(NBT.parseNBT(snbt))
    }

    companion object {
        fun empty(): KSLNBTCompound = KSLNBTCompound(NBT.createNBTObject())
        fun parse(snbt: String): KSLNBTCompound {
            KSLNBTSnbtPolicy.validate(snbt)
            return KSLNBTCompound(NBT.parseNBT(snbt))
        }
    }
}
