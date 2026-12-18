package ru.privateserver.ksl.nbt

import de.tr7zw.changeme.nbtapi.iface.ReadWriteNBT
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import java.util.UUID

class KSLNBTCompoundTest {
    @Test
    fun `reads and writes scalar values`() {
        val nbt = KSLNBTCompound(fakeNbt())
        nbt.setString("owner", "Alex")
        nbt.setInt("level", 7)
        nbt.setDouble("bonus", 1.25)
        nbt.setBoolean("enabled", true)
        assertEquals("Alex", nbt.string("owner"))
        assertEquals(7, nbt.int("level"))
        assertEquals(1.25, nbt.double("bonus"))
        assertEquals(true, nbt.boolean("enabled"))
        assertNull(nbt.string("missing"))
        assertEquals(setOf("owner", "level", "bonus", "enabled"), nbt.keys())
    }

    @Test
    fun nullableGettersReturnNullForMissingKeysWithoutPrimitiveFallbacks() {
        val nbt = KSLNBTCompound(fakeNbt())

        assertNull(nbt.string("missing"))
        assertNull(nbt.uuid("missing"))
        assertNull(nbt.itemStack("missing"))
        assertNull(nbt.itemStackArray("missing"))
        assertNull(nbt.byteArray("missing"))
        assertNull(nbt.intArray("missing"))
        assertNull(nbt.longArray("missing"))
        assertNull(nbt.type("missing"))
        nbt.getOrCreateCompound("nested")
        assertNull(nbt.stringAt("nested.missing"))
        assertNull(nbt.intAt("nested.missing"))
        assertNull(nbt.itemStackAt("nested.item"))
        assertNull(nbt.itemStackArrayAt("nested.items"))
    }

    @Test
    fun `creates nested compounds and removes keys`() {
        val nbt = KSLNBTCompound(fakeNbt())
        nbt.getOrCreateCompound("profile").setString("rank", "builder")
        assertEquals("builder", nbt.compound("profile")?.string("rank"))
        assertTrue(nbt.remove("profile"))
        assertFalse(nbt.remove("profile"))
        assertNull(nbt.compound("profile"))
    }


    @Test
    fun nestedPathHelpersReadAndWriteCompoundLeaves() {
        val nbt = KSLNBTCompound(fakeNbt())
        nbt.setStringAt("profile.stats.rank", "builder")
        nbt.setIntAt("profile.stats.level", 7)

        assertEquals("builder", nbt.stringAt("profile.stats.rank"))
        assertEquals(7, nbt.intAt("profile.stats.level"))
        assertEquals("builder", nbt.compoundAt("profile.stats")?.string("rank"))
        assertNull(nbt.stringAt("profile.missing.value"))
    }

    @Test
    fun nestedPathHelpersCoverPrimitiveTypesArraysAndRemoval() {
        val nbt = KSLNBTCompound(fakeNbt())
        nbt.setByteAt("profile.flags.mask", 3)
        nbt.setShortAt("profile.stats.rank", 12)
        nbt.setFloatAt("profile.stats.progress", 0.75f)
        nbt.setByteArrayAt("profile.data.bytes", byteArrayOf(1, 2))
        nbt.setIntArrayAt("profile.data.ids", intArrayOf(4, 5))
        nbt.setLongArrayAt("profile.data.timestamps", longArrayOf(6L, 7L))

        assertEquals(3.toByte(), nbt.byteAt("profile.flags.mask"))
        assertEquals(12.toShort(), nbt.shortAt("profile.stats.rank"))
        assertEquals(0.75f, nbt.floatAt("profile.stats.progress"))
        assertEquals(listOf<Byte>(1, 2), nbt.byteArrayAt("profile.data.bytes")?.toList())
        assertEquals(listOf(4, 5), nbt.intArrayAt("profile.data.ids")?.toList())
        assertEquals(listOf(6L, 7L), nbt.longArrayAt("profile.data.timestamps")?.toList())
        assertTrue(nbt.hasAt("profile.stats.rank"))
        assertNull(nbt.typeAt("profile.stats.missing"))

        assertTrue(nbt.removeAt("profile.stats.rank"))
        assertFalse(nbt.removeAt("profile.stats.rank"))
        assertFalse(nbt.removeAt("profile.missing.value"))
        assertNull(nbt.intAt("profile.stats.rank"))
    }

    @Test
    fun nestedPathHelpersReadAndWriteUuidValues() {
        val nbt = KSLNBTCompound(fakeNbt())
        val owner = UUID.fromString("123e4567-e89b-12d3-a456-426614174000")

        nbt.setUuidAt("profile.identity.owner", owner)

        assertEquals(owner, nbt.uuidAt("profile.identity.owner"))
        assertTrue(nbt.hasAt("profile.identity.owner"))
    }

    @Test
    fun nestedPathHelpersRejectUnsafeSegments() {
        val nbt = KSLNBTCompound(fakeNbt())
        assertThrows(IllegalArgumentException::class.java) { nbt.setStringAt("../outside", "x") }
        assertThrows(IllegalArgumentException::class.java) { nbt.intAt("profile..level") }
    }

    private fun fakeNbt(values: MutableMap<String, Any?> = linkedMapOf()): ReadWriteNBT {
        val handler = InvocationHandler { proxy, method, arguments ->
            val args = arguments ?: emptyArray()
            val key = args.firstOrNull() as? String
            when (method.name) {
                "getKeys" -> values.keys.toSet()
                "hasTag" -> values.containsKey(key)
                "getString" -> values[key] as? String
                "getUUID" -> values[key] as? UUID
                "getItemStack", "getItemStackArray", "getType" -> null
                "getByte" -> values[key] as? Byte ?: 0.toByte()
                "getShort" -> values[key] as? Short ?: 0.toShort()
                "getInteger" -> values[key] as? Int ?: 0
                "getFloat" -> values[key] as? Float ?: 0f
                "getDouble" -> values[key] as? Double ?: 0.0
                "getBoolean" -> values[key] as? Boolean ?: false
                "getByteArray" -> values[key] as? ByteArray
                "getIntArray" -> values[key] as? IntArray
                "getLongArray" -> values[key] as? LongArray
                "setString", "setByte", "setShort", "setInteger", "setFloat", "setDouble", "setBoolean",
                "setUUID", "setByteArray", "setIntArray", "setLongArray" -> { values[key!!] = args[1]; null }
                "getCompound" -> values[key] as? ReadWriteNBT
                "getOrCreateCompound" -> values.getOrPut(key!!) { fakeNbt() } as ReadWriteNBT
                "removeKey" -> { values.remove(key); null }
                "toString" -> values.toString()
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args.firstOrNull()
                else -> error("Unexpected NBT test method: ${method.name}")
            }
        }
        return Proxy.newProxyInstance(
            ReadWriteNBT::class.java.classLoader,
            arrayOf(ReadWriteNBT::class.java),
            handler
        ) as ReadWriteNBT
    }
}
